package com.example.demo.Controller;

import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.AuctionCheckoutForm;
import com.example.demo.dto.AuctionCheckoutRequest;
import com.example.demo.dto.BidForm;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AuctionOrderService;
import com.example.demo.service.AuctionQueryService;
import com.example.demo.service.AuctionService;
import com.example.demo.service.BiddingService;
import com.example.demo.service.CustomerOrderService;
import com.example.demo.service.WinnerService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;

import java.math.BigDecimal;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;

@Controller
public class AuctionPageController {

    private static final int PAGE_SIZE = 12;

    private final AuctionQueryService queryService;
    private final AuctionService auctionService;
    private final WinnerService winnerService;
    private final BiddingService biddingService;
    private final AuctionOrderService auctionOrderService;
    private final CustomerOrderService customerOrderService;
    private final com.example.demo.Repository.CategoryRepository categoryRepository;
    private final Clock clock;
    @Value("${app.auction.extend-window-minutes:2}")
    private int extendWindowMinutes;
    @Value("${app.auction.extend-by-minutes:2}")
    private int extendByMinutes;
    @Value("${app.auction.payment-hours:48}")
    private int paymentHours;

    public AuctionPageController(AuctionQueryService queryService,
                                 AuctionService auctionService,
                                 WinnerService winnerService,
                                 BiddingService biddingService,
                                 AuctionOrderService auctionOrderService,
                                 CustomerOrderService customerOrderService,
                                 com.example.demo.Repository.CategoryRepository categoryRepository,
                                 Clock auctionClock) {
        this.queryService = queryService;
        this.auctionService = auctionService;
        this.winnerService = winnerService;
        this.biddingService = biddingService;
        this.auctionOrderService = auctionOrderService;
        this.customerOrderService = customerOrderService;
        this.categoryRepository = categoryRepository;
        this.clock = auctionClock;
    }

    @InitBinder("checkoutForm")
    public void trimCheckoutFields(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping("/auctions")
    public String auctions(@RequestParam(defaultValue = "LIVE") String tab,
                           @RequestParam(required = false) Long categoryId,
                           @RequestParam(required = false) ConditionGrade grade,
                           @RequestParam(required = false) BigDecimal minPrice,
                           @RequestParam(required = false) BigDecimal maxPrice,
                           @RequestParam(defaultValue = "ending-soonest") String sort,
                           @RequestParam(defaultValue = "0") int page,
                           Model model) {
        if ("ENDED".equalsIgnoreCase(tab)) {
            winnerService.closeDueAuctions();
        }
        Page<AuctionApiDtos.AuctionCard> auctions =
                queryService.browse(tab, categoryId, grade, minPrice, maxPrice, sort, page, PAGE_SIZE);
        model.addAttribute("auctions", auctions);
        model.addAttribute("categories", categoryRepository.findAll(Sort.by("name")));
        model.addAttribute("grades", ConditionGrade.values());
        model.addAttribute("tab", tab.toUpperCase());
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("grade", grade);
        model.addAttribute("minPrice", minPrice);
        model.addAttribute("maxPrice", maxPrice);
        model.addAttribute("sort", sort);
        addTimeAttributes(model);
        return "shop/auctions";
    }

    @GetMapping("/auctions/{auctionId}")
    public String auctionDetail(@PathVariable Long auctionId, Principal principal, Model model) {
        synchronizeLifecycle(auctionId);
        AuctionApiDtos.AuctionDetail auction = queryService.publicDetail(auctionId);
        model.addAttribute("auction", auction);
        model.addAttribute("bidState", queryService.customerBidState(
                auctionId, principal == null ? null : principal.getName()));
        model.addAttribute("bidForm", new BidForm());
        model.addAttribute("loginContinue", "/auctions/" + auctionId);
        model.addAttribute("extendWindowMinutes", extendWindowMinutes);
        model.addAttribute("extendByMinutes", extendByMinutes);
        model.addAttribute("paymentHours", paymentHours);
        addTimeAttributes(model);
        return "shop/auction-detail";
    }

    @PostMapping("/auctions/{auctionId}/bid")
    public String submitBid(@PathVariable Long auctionId,
                            @Valid @ModelAttribute("bidForm") BidForm form,
                            BindingResult result,
                            Principal principal,
                            RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) {
            String message = result.getFieldError("amount") == null
                    ? "Enter a valid bid amount"
                    : result.getFieldError("amount").getDefaultMessage();
            redirectAttributes.addFlashAttribute("errorMessage", message);
            return "redirect:/auctions/" + auctionId;
        }
        try {
            synchronizeLifecycle(auctionId);
            BiddingService.BidResult bid = biddingService.placeManualBid(
                    auctionId, principal.getName(), form.getAmount());
            redirectAttributes.addFlashAttribute("successMessage",
                    bid.submittedBidIsWinning() ? "Your bid was placed." :
                            "Your bid was placed, but another bidder is currently leading.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/auctions/" + auctionId;
    }

    @GetMapping("/my-bids")
    public String myBids(@RequestParam(defaultValue = "0") int page,
                         Principal principal, Model model) {
        winnerService.closeDueAuctions();
        winnerService.expireDueWinners();
        model.addAttribute("bids", queryService.myBids(principal.getName(), page, PAGE_SIZE));
        model.addAttribute("wins", queryService.myWins(principal.getName(), 0, PAGE_SIZE));
        return "shop/my-bids";
    }

    @GetMapping("/auction-winners/{auctionId}/purchase")
    public String purchasePage(@PathVariable Long auctionId, Principal principal,
                               Model model, RedirectAttributes redirectAttributes) {
        winnerService.expireIfDue(auctionId);
        AuctionApiDtos.AuctionWinner winner =
                queryService.currentWinner(auctionId, principal.getName(), false);
        if (winner.orderNumber() != null) {
            return "redirect:/my-orders/" + winner.orderNumber();
        }
        AuctionCheckoutForm form = new AuctionCheckoutForm();
        try {
            var profile = customerOrderService.profile(principal.getName());
            form.setContactPhone(profile.phone());
            form.setShippingAddress(profile.address());
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/my-bids";
        }
        return purchaseView(model, winner, form, false);
    }

    @PostMapping("/auction-winners/{auctionId}/purchase")
    public String submitPurchase(@PathVariable Long auctionId,
                                 @Valid @ModelAttribute("checkoutForm") AuctionCheckoutForm form,
                                 BindingResult result, Principal principal,
                                 Model model, RedirectAttributes redirectAttributes) {
        AuctionApiDtos.AuctionWinner winner =
                queryService.currentWinner(auctionId, principal.getName(), false);
        if (result.hasErrors()) {
            return purchaseView(model, winner, form, false);
        }
        try {
            AuctionApiDtos.PurchaseCreated order = auctionOrderService.createWinnerOrder(
                    auctionId, toRequest(form), principal.getName(), false);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Your purchase was created. Complete payment using the selected method.");
            return "redirect:/my-orders/" + order.orderNumber();
        } catch (BusinessException e) {
            result.reject("purchase", e.getMessage());
            return purchaseView(model, winner, form, false);
        }
    }

    private String purchaseView(Model model, AuctionApiDtos.AuctionWinner winner,
                                AuctionCheckoutForm form, boolean staffView) {
        model.addAttribute("winner", winner);
        model.addAttribute("checkoutForm", form);
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("staffView", staffView);
        return "shop/auction-purchase";
    }

    private static AuctionCheckoutRequest toRequest(AuctionCheckoutForm form) {
        return new AuctionCheckoutRequest(form.getShippingAddress(), form.getContactPhone(),
                form.getPaymentMethod(), form.getNote());
    }

    private void synchronizeLifecycle(Long auctionId) {
        auctionService.activateScheduledAuctionIfDue(auctionId);
        winnerService.closeIfDue(auctionId);
        winnerService.expireIfDue(auctionId);
    }

    private void addTimeAttributes(Model model) {
        Instant now = Instant.now(clock);
        model.addAttribute("serverNow", now);
        model.addAttribute("shopTimeZone", clock.getZone().getId());
    }
}
