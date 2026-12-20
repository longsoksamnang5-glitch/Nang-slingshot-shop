package com.example.demo.Controller;

import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.AuctionCheckoutForm;
import com.example.demo.dto.AuctionCheckoutRequest;
import com.example.demo.dto.AuctionForm;
import com.example.demo.dto.ProductForm;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.service.AuctionAdminService;
import com.example.demo.service.AuctionOrderService;
import com.example.demo.service.AuctionQueryService;
import com.example.demo.service.AuctionService;
import com.example.demo.service.ProductService;
import com.example.demo.service.WinnerService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.Clock;

@Controller
@RequestMapping("/admin")
public class AdminAuctionPageController {

    private static final int PAGE_SIZE = 20;

    private final AuctionQueryService queryService;
    private final AuctionService auctionService;
    private final AuctionAdminService auctionAdminService;
    private final WinnerService winnerService;
    private final AuctionOrderService auctionOrderService;
    private final ProductService productService;
    private final CategoryRepository categoryRepository;
    private final Clock clock;

    public AdminAuctionPageController(AuctionQueryService queryService,
                                      AuctionService auctionService,
                                      AuctionAdminService auctionAdminService,
                                      WinnerService winnerService,
                                      AuctionOrderService auctionOrderService,
                                      ProductService productService,
                                      CategoryRepository categoryRepository,
                                      Clock auctionClock) {
        this.queryService = queryService;
        this.auctionService = auctionService;
        this.auctionAdminService = auctionAdminService;
        this.winnerService = winnerService;
        this.auctionOrderService = auctionOrderService;
        this.productService = productService;
        this.categoryRepository = categoryRepository;
        this.clock = auctionClock;
    }

    @InitBinder({"auctionForm", "checkoutForm"})
    public void trimTextInputs(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
        if ("auctionForm".equals(binder.getObjectName())) {
            binder.setDisallowedFields("currentImageUrl");
        }
    }

    @GetMapping("/auctions")
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) AuctionStatus status,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        auctionService.activateDueScheduledAuctions();
        winnerService.closeDueAuctions();
        winnerService.expireDueWinners();
        model.addAttribute("auctions", queryService.adminSearch(keyword, status, page, PAGE_SIZE));
        model.addAttribute("keyword", keyword);
        model.addAttribute("status", status);
        model.addAttribute("statuses", AuctionStatus.values());
        model.addAttribute("serverNow", java.time.Instant.now(clock));
        model.addAttribute("pageTitle", "Auctions");
        return "admin/auctions/list";
    }

    @GetMapping("/auctions/new")
    public String newAuction(Model model) {
        model.addAttribute("auctionForm", new AuctionForm());
        return auctionFormView(model, null, false);
    }

    @PostMapping("/auctions")
    public String createAuction(@Valid @ModelAttribute("auctionForm") AuctionForm form,
                                BindingResult result,
                                @RequestParam(value = "image", required = false) MultipartFile image,
                                Principal principal, Model model,
                                RedirectAttributes redirectAttributes) {
        if (image == null || image.isEmpty()) {
            result.reject("image", "Please upload an item image");
        }
        if (!result.hasErrors()) {
            try {
                var auction = auctionService.createAuctionWithNewItem(form, image, principal.getName());
                redirectAttributes.addFlashAttribute("successMessage", "Auction created.");
                return "redirect:/admin/auctions/" + auction.getId();
            } catch (BusinessException e) {
                result.reject("auction", e.getMessage());
            }
        }
        return auctionFormView(model, null, false);
    }

    @GetMapping("/auctions/{auctionId}/edit")
    public String editAuction(@PathVariable Long auctionId, Model model,
                              RedirectAttributes redirectAttributes) {
        AuctionApiDtos.AuctionAdminDetail auction = currentAuction(auctionId);
        if (auction.auction().effectiveStatus() != AuctionStatus.SCHEDULED) {
            redirectAttributes.addFlashAttribute("errorMessage", "Only a scheduled auction can be edited.");
            return "redirect:/admin/auctions/" + auctionId;
        }
        model.addAttribute("auctionForm", toForm(auction,
                productService.getForm(auction.auction().productId())));
        return auctionFormView(model, auction, true);
    }

    @PostMapping("/auctions/{auctionId}")
    public String updateAuction(@PathVariable Long auctionId,
                                @Valid @ModelAttribute("auctionForm") AuctionForm form,
                                BindingResult result,
                                @RequestParam(value = "image", required = false) MultipartFile image,
                                Principal principal, Model model,
                                RedirectAttributes redirectAttributes) {
        AuctionApiDtos.AuctionAdminDetail auction = currentAuction(auctionId);
        if (!result.hasErrors()) {
            try {
                auctionService.editScheduledAuction(auctionId, form, image, principal.getName());
                redirectAttributes.addFlashAttribute("successMessage", "Auction updated.");
                return "redirect:/admin/auctions/" + auctionId;
            } catch (BusinessException e) {
                result.reject("auction", e.getMessage());
            }
        }
        form.setCurrentImageUrl(productService.getForm(auction.auction().productId()).getCurrentImageUrl());
        return auctionFormView(model, auction, true);
    }

    @PostMapping("/auctions/{auctionId}/delete")
    public String deleteAuction(@PathVariable Long auctionId, Principal principal,
                                RedirectAttributes redirectAttributes) {
        try {
            auctionService.deleteUnbidAuction(auctionId, principal.getName());
            redirectAttributes.addFlashAttribute("successMessage", "Auction deleted. Its item was retained.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/auctions";
    }

    @GetMapping("/auctions/{auctionId}")
    public String detail(@PathVariable Long auctionId, Model model) {
        AuctionApiDtos.AuctionAdminDetail auction = currentAuction(auctionId);
        model.addAttribute("auction", auction);
        model.addAttribute("item", productService.getForm(auction.auction().productId()));
        model.addAttribute("pageTitle", "Auction details");
        return "admin/auctions/detail";
    }

    @PostMapping("/auctions/{auctionId}/cancel")
    public String cancel(@PathVariable Long auctionId, @RequestParam String reason,
                         Principal principal, RedirectAttributes redirectAttributes) {
        try {
            auctionService.cancelAuction(auctionId, reason, principal.getName());
            redirectAttributes.addFlashAttribute("successMessage", "Auction cancelled.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/auctions/" + auctionId;
    }

    @PostMapping("/auctions/{auctionId}/bids/{bidId}/void")
    public String voidBid(@PathVariable Long auctionId, @PathVariable Long bidId,
                          @RequestParam String reason, Principal principal,
                          RedirectAttributes redirectAttributes) {
        try {
            auctionAdminService.voidBid(auctionId, bidId, reason, principal.getName());
            redirectAttributes.addFlashAttribute("successMessage", "Bid voided.");
        } catch (BusinessException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/auctions/" + auctionId;
    }

    @GetMapping("/auction-winners")
    public String winners(@RequestParam(defaultValue = "0") int page, Model model) {
        winnerService.closeDueAuctions();
        winnerService.expireDueWinners();
        model.addAttribute("winners", queryService.winners(page, PAGE_SIZE));
        model.addAttribute("pageTitle", "Auction winners");
        return "admin/auctions/winners";
    }

    @GetMapping("/auction-winners/{auctionId}/purchase")
    public String staffPurchasePage(@PathVariable Long auctionId, Model model) {
        winnerService.expireIfDue(auctionId);
        AuctionApiDtos.AuctionWinner winner = queryService.currentWinner(auctionId, null, true);
        return purchaseView(model, winner, new AuctionCheckoutForm());
    }

    @PostMapping("/auction-winners/{auctionId}/purchase")
    public String staffCreateOrder(@PathVariable Long auctionId,
                                   @Valid @ModelAttribute("checkoutForm") AuctionCheckoutForm form,
                                   BindingResult result, Principal principal, Model model,
                                   RedirectAttributes redirectAttributes) {
        AuctionApiDtos.AuctionWinner winner = queryService.currentWinner(auctionId, null, true);
        if (!result.hasErrors()) {
            try {
                AuctionApiDtos.PurchaseCreated order = auctionOrderService.createWinnerOrder(
                        auctionId, new AuctionCheckoutRequest(form.getShippingAddress(),
                                form.getContactPhone(), form.getPaymentMethod(), form.getNote()),
                        principal.getName(), true);
                redirectAttributes.addFlashAttribute("successMessage", "Winner order created.");
                return "redirect:/admin/orders";
            } catch (BusinessException e) {
                result.reject("purchase", e.getMessage());
            }
        }
        return purchaseView(model, winner, form);
    }

    private AuctionApiDtos.AuctionAdminDetail currentAuction(Long auctionId) {
        auctionService.activateScheduledAuctionIfDue(auctionId);
        winnerService.closeIfDue(auctionId);
        winnerService.expireIfDue(auctionId);
        return queryService.adminDetail(auctionId);
    }

    private String auctionFormView(Model model, AuctionApiDtos.AuctionAdminDetail auction,
                                   boolean editMode) {
        model.addAttribute("categories", categoryRepository.findAll(Sort.by("name")));
        model.addAttribute("auction", auction);
        model.addAttribute("editMode", editMode);
        model.addAttribute("formAction", editMode
                ? "/admin/auctions/" + auction.auction().id() : "/admin/auctions");
        model.addAttribute("shopTimeZone", clock.getZone().getId());
        model.addAttribute("pageTitle", editMode ? "Edit scheduled auction" : "New auction");
        return "admin/auctions/form";
    }

    private static AuctionForm toForm(AuctionApiDtos.AuctionAdminDetail auction, ProductForm product) {
        AuctionForm form = new AuctionForm();
        form.setItemName(product.getName());
        form.setDescription(product.getDescription());
        form.setCategoryId(product.getCategoryId());
        form.setCurrentImageUrl(product.getCurrentImageUrl());
        form.setStartingPrice(auction.startingPrice());
        form.setReservePrice(auction.reservePrice());
        form.setMinIncrement(auction.minIncrement());
        form.setBuyNowPrice(auction.buyNowPrice());
        form.setStartTime(auction.auction().startTime());
        form.setEndTime(auction.auction().endTime());
        return form;
    }

    private String purchaseView(Model model, AuctionApiDtos.AuctionWinner winner,
                                AuctionCheckoutForm form) {
        model.addAttribute("winner", winner);
        model.addAttribute("checkoutForm", form);
        model.addAttribute("paymentMethods", PaymentMethod.values());
        model.addAttribute("staffView", true);
        model.addAttribute("pageTitle", "Create winner order");
        return "admin/auctions/purchase";
    }
}
