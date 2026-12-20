package com.example.demo.Entity;

import com.example.demo.enums.AuctionWinnerStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "auction_winners",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_auction_winner_auction", columnNames = "auction_id"),
                @UniqueConstraint(name = "uk_auction_winner_order", columnNames = "order_id")
        },
        indexes = {
                @Index(name = "idx_auction_winner_status_deadline", columnList = "status,payment_deadline"),
                @Index(name = "idx_auction_winner_user_status", columnList = "winner_id,status")
        })
public class AuctionWinner {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auction_id", nullable = false, unique = true)
    private Auction auction;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "winning_bid_id", nullable = false, unique = true)
    private Bid winningBid;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "winner_id", nullable = false)
    private ApplicationUser winner;

    @NotNull
    @Column(name = "winning_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal winningAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuctionWinnerStatus status = AuctionWinnerStatus.PENDING_PAYMENT;

    @NotNull
    @Column(name = "payment_deadline", nullable = false)
    private LocalDateTime paymentDeadline;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", unique = true)
    private Order order;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    private Long version;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Auction getAuction() { return auction; }
    public void setAuction(Auction auction) { this.auction = auction; }
    public Bid getWinningBid() { return winningBid; }
    public void setWinningBid(Bid winningBid) { this.winningBid = winningBid; }
    public ApplicationUser getWinner() { return winner; }
    public void setWinner(ApplicationUser winner) { this.winner = winner; }
    public BigDecimal getWinningAmount() { return winningAmount; }
    public void setWinningAmount(BigDecimal winningAmount) { this.winningAmount = winningAmount; }
    public AuctionWinnerStatus getStatus() { return status; }
    public void setStatus(AuctionWinnerStatus status) { this.status = status; }
    public LocalDateTime getPaymentDeadline() { return paymentDeadline; }
    public void setPaymentDeadline(LocalDateTime paymentDeadline) { this.paymentDeadline = paymentDeadline; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public Order getOrder() { return order; }
    public void setOrder(Order order) { this.order = order; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public Long getVersion() { return version; }
}
