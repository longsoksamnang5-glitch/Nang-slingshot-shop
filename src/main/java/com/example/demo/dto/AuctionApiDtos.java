package com.example.demo.dto;

import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.AuctionWinnerStatus;
import com.example.demo.enums.BidSource;
import com.example.demo.enums.BidStatus;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;
import com.example.demo.enums.SaleMode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

public final class AuctionApiDtos {

    private AuctionApiDtos() {}

    public record AuctionCard(
            Long id,
            Long productId,
            String productName,
            String imageUrl,
            Long categoryId,
            String categoryName,
            ConditionGrade conditionGrade,
            BigDecimal currentPrice,
            long bidCount,
            LocalDateTime startTime,
            LocalDateTime endTime,
            Instant endTimeInstant,
            AuctionStatus effectiveStatus,
            long secondsRemaining,
            BigDecimal minNextBid,
            boolean reserveMet
    ) {}

    public record PublicBid(
            BigDecimal amount,
            LocalDateTime placedAt,
            String bidderName
    ) {}

    public record AuctionDetail(
            AuctionCard auction,
            List<String> imageUrls,
            String description,
            String conditionNotes,
            String knownDefects,
            String includedItems,
            Integer yearBought,
            BigDecimal originalPrice,
            List<PublicBid> recentBids
    ) {}

    public record AuctionLive(
            Instant serverNow,
            Instant endTime,
            AuctionStatus status,
            BigDecimal currentPrice,
            BigDecimal minNextBid,
            long bidCount,
            List<PublicBid> newestBids
    ) {}

    public record AdminBid(
            Long id,
            String bidderName,
            String phone,
            BigDecimal amount,
            LocalDateTime placedAt,
            BidStatus status,
            BidSource source
    ) {}

    public record AuctionActivity(
            AuctionHistoryType type,
            LocalDateTime occurredAt,
            String actorName,
            BigDecimal amount,
            String details
    ) {}

    public record AuctionAdminDetail(
            AuctionCard auction,
            BigDecimal startingPrice,
            BigDecimal reservePrice,
            BigDecimal minIncrement,
            BigDecimal buyNowPrice,
            String cancelReason,
            List<AdminBid> bids,
            List<AuctionActivity> activity,
            AuctionWinner winner
    ) {}

    public record SecondHandProduct(
            Long productId,
            String name,
            String sku,
            Long categoryId,
            String categoryName,
            String description,
            BigDecimal sellingPrice,
            int stockQuantity,
            ProductStatus status,
            String imageUrl,
            List<String> imageUrls,
            ConditionGrade conditionGrade,
            String conditionNotes,
            String knownDefects,
            String includedItems,
            Integer yearBought,
            BigDecimal originalPrice,
            SaleMode saleMode
    ) {
        public Integer savingsPercent() {
            if (originalPrice == null || originalPrice.signum() <= 0
                    || originalPrice.compareTo(sellingPrice) <= 0) {
                return null;
            }
            return originalPrice.subtract(sellingPrice)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(originalPrice, 0, java.math.RoundingMode.HALF_UP)
                    .intValue();
        }
    }

    public record MyAuctionActivity(
            Long auctionId,
            Long productId,
            String productName,
            BigDecimal myHighestBid,
            BigDecimal currentPrice,
            String status,
            AuctionWinnerStatus winnerStatus,
            LocalDateTime paymentDeadline,
            String orderNumber
    ) {}

    public record AuctionWinner(
            Long auctionId,
            String productName,
            String winnerName,
            String phone,
            BigDecimal winningAmount,
            AuctionWinnerStatus status,
            LocalDateTime paymentDeadline,
            Long orderId,
            String orderNumber
    ) {}

    public record PurchaseCreated(
            Long orderId,
            String orderNumber,
            BigDecimal totalAmount,
            String status
    ) {}

    public record CustomerBidState(boolean hasBid, boolean winning, boolean outbid) {}

    public record AuctionProductOption(
            Long id,
            String name,
            String sku,
            String categoryName,
            String imageUrl,
            int stockQuantity
    ) {}

    public record SecondHandProductAdmin(
            SecondHandProduct product,
            BigDecimal costPrice,
            int minStockAlert
    ) {}
}
