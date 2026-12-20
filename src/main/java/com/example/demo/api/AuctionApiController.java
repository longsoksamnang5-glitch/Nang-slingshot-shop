package com.example.demo.api;

import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.AuctionCheckoutRequest;
import com.example.demo.dto.BidRequest;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.service.AuctionOrderService;
import com.example.demo.service.AuctionQueryService;
import com.example.demo.service.AuctionService;
import com.example.demo.service.BiddingService;
import com.example.demo.service.WinnerService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.net.URI;
import java.security.Principal;

@RestController
@RequestMapping("/api")
public class AuctionApiController {

    private final AuctionQueryService queryService;
    private final AuctionService auctionService;
    private final WinnerService winnerService;
    private final BiddingService biddingService;
    private final AuctionOrderService auctionOrderService;

    public AuctionApiController(AuctionQueryService queryService,
                                AuctionService auctionService,
                                WinnerService winnerService,
                                BiddingService biddingService,
                                AuctionOrderService auctionOrderService) {
        this.queryService = queryService;
        this.auctionService = auctionService;
        this.winnerService = winnerService;
        this.biddingService = biddingService;
        this.auctionOrderService = auctionOrderService;
    }

    @GetMapping("/auctions")
    public Page<AuctionApiDtos.AuctionCard> browse(
            @RequestParam(defaultValue = "LIVE") String tab,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) ConditionGrade grade,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "ending-soonest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        if ("ENDED".equalsIgnoreCase(tab)) {
            winnerService.closeDueAuctions();
        }
        return queryService.browse(tab, categoryId, grade, minPrice, maxPrice, sort, page, size);
    }

    @GetMapping("/auctions/{auctionId}")
    public AuctionApiDtos.AuctionDetail detail(@PathVariable Long auctionId) {
        synchronizeLifecycle(auctionId);
        return queryService.publicDetail(auctionId);
    }

    @GetMapping("/auctions/{auctionId}/live")
    public AuctionApiDtos.AuctionLive live(@PathVariable Long auctionId) {
        synchronizeLifecycle(auctionId);
        return queryService.live(auctionId);
    }

    @GetMapping("/auctions/{auctionId}/my-state")
    public AuctionApiDtos.CustomerBidState myState(@PathVariable Long auctionId,
                                                    Principal principal) {
        return queryService.customerBidState(auctionId, principal.getName());
    }

    @PostMapping("/auctions/{auctionId}/bids")
    public BiddingService.BidResult bid(@PathVariable Long auctionId,
                                        @Valid @RequestBody BidRequest request,
                                        Principal principal) {
        synchronizeLifecycle(auctionId);
        return biddingService.placeManualBid(auctionId, principal.getName(), request.amount());
    }

    @PostMapping("/auctions/{auctionId}/proxy-maximum")
    public BiddingService.BidResult setProxyMaximum(@PathVariable Long auctionId,
                                                    @Valid @RequestBody BidRequest request,
                                                    Principal principal) {
        synchronizeLifecycle(auctionId);
        return biddingService.setProxyMaximum(auctionId, principal.getName(), request.amount());
    }

    @GetMapping("/me/auction-bids")
    public Page<AuctionApiDtos.MyAuctionActivity> myBids(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal) {
        winnerService.closeDueAuctions();
        return queryService.myBids(principal.getName(), page, size);
    }

    @GetMapping("/me/auction-wins")
    public Page<AuctionApiDtos.AuctionWinner> myWins(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Principal principal) {
        winnerService.closeDueAuctions();
        winnerService.expireDueWinners();
        return queryService.myWins(principal.getName(), page, size);
    }

    @PostMapping("/auction-winners/{auctionId}/purchase")
    public ResponseEntity<AuctionApiDtos.PurchaseCreated> purchase(
            @PathVariable Long auctionId,
            @Valid @RequestBody AuctionCheckoutRequest request,
            Principal principal) {
        AuctionApiDtos.PurchaseCreated created =
                auctionOrderService.createWinnerOrder(auctionId, request, principal.getName(), false);
        return ResponseEntity.created(URI.create("/api/orders/" + created.orderId())).body(created);
    }

    private void synchronizeLifecycle(Long auctionId) {
        auctionService.activateScheduledAuctionIfDue(auctionId);
        winnerService.closeIfDue(auctionId);
        winnerService.expireIfDue(auctionId);
    }
}
