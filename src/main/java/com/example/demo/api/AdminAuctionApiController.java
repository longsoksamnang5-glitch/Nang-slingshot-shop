package com.example.demo.api;

import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.AuctionCheckoutRequest;
import com.example.demo.dto.AuctionReasonRequest;
import com.example.demo.dto.AuctionRequest;
import com.example.demo.dto.AuctionUpdateRequest;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.service.AuctionAdminService;
import com.example.demo.service.AuctionOrderService;
import com.example.demo.service.AuctionQueryService;
import com.example.demo.service.AuctionService;
import com.example.demo.service.WinnerService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.security.Principal;

@RestController
@RequestMapping("/api/admin")
public class AdminAuctionApiController {

    private final AuctionQueryService queryService;
    private final AuctionService auctionService;
    private final AuctionAdminService auctionAdminService;
    private final WinnerService winnerService;
    private final AuctionOrderService auctionOrderService;

    public AdminAuctionApiController(AuctionQueryService queryService,
                                    AuctionService auctionService,
                                    AuctionAdminService auctionAdminService,
                                    WinnerService winnerService,
                                    AuctionOrderService auctionOrderService) {
        this.queryService = queryService;
        this.auctionService = auctionService;
        this.auctionAdminService = auctionAdminService;
        this.winnerService = winnerService;
        this.auctionOrderService = auctionOrderService;
    }

    @GetMapping("/auctions")
    public Page<AuctionApiDtos.AuctionCard> searchAuctions(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) AuctionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        auctionService.activateDueScheduledAuctions();
        winnerService.closeDueAuctions();
        winnerService.expireDueWinners();
        return queryService.adminSearch(keyword, status, page, size);
    }

    @PostMapping("/auctions")
    public ResponseEntity<AuctionApiDtos.AuctionAdminDetail> createAuction(
            @Valid @RequestBody AuctionRequest request,
            Principal principal) {
        var saved = auctionService.createAuction(request.productId(), request.startingPrice(),
                request.reservePrice(), request.minIncrement(), request.buyNowPrice(),
                request.startTime(), request.endTime(), principal.getName());
        return ResponseEntity.created(URI.create("/api/admin/auctions/" + saved.getId()))
                .body(queryService.adminDetail(saved.getId()));
    }

    @PutMapping("/auctions/{auctionId}")
    public AuctionApiDtos.AuctionAdminDetail editAuction(
            @PathVariable Long auctionId,
            @Valid @RequestBody AuctionUpdateRequest request,
            Principal principal) {
        auctionService.editScheduledAuction(auctionId, request.startingPrice(),
                request.reservePrice(), request.minIncrement(), request.buyNowPrice(),
                request.startTime(), request.endTime(), principal.getName());
        return queryService.adminDetail(auctionId);
    }

    @PostMapping("/auctions/{auctionId}/cancel")
    public ResponseEntity<Void> cancelAuction(@PathVariable Long auctionId,
                                              @Valid @RequestBody AuctionReasonRequest request,
                                              Principal principal) {
        auctionService.cancelAuction(auctionId, request.reason(), principal.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/auctions/{auctionId}")
    public AuctionApiDtos.AuctionAdminDetail auctionDetail(@PathVariable Long auctionId) {
        auctionService.activateScheduledAuctionIfDue(auctionId);
        winnerService.closeIfDue(auctionId);
        winnerService.expireIfDue(auctionId);
        return queryService.adminDetail(auctionId);
    }

    @PostMapping("/auctions/{auctionId}/bids/{bidId}/void")
    public ResponseEntity<Void> voidBid(@PathVariable Long auctionId,
                                        @PathVariable Long bidId,
                                        @Valid @RequestBody AuctionReasonRequest request,
                                        Principal principal) {
        auctionAdminService.voidBid(auctionId, bidId, request.reason(), principal.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/auction-winners")
    public Page<AuctionApiDtos.AuctionWinner> winners(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        winnerService.closeDueAuctions();
        winnerService.expireDueWinners();
        return queryService.winners(page, size);
    }

    @PostMapping("/auction-winners/{auctionId}/purchase")
    public ResponseEntity<AuctionApiDtos.PurchaseCreated> createWinnerOrder(
            @PathVariable Long auctionId,
            @Valid @RequestBody AuctionCheckoutRequest request,
            Principal principal) {
        AuctionApiDtos.PurchaseCreated created =
                auctionOrderService.createWinnerOrder(auctionId, request, principal.getName(), true);
        return ResponseEntity.created(URI.create("/api/orders/" + created.orderId())).body(created);
    }
}
