package com.example.demo.Entity;

import com.example.demo.enums.AuctionHistoryType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "auction_history",
        indexes = {
                @Index(name = "idx_auction_history_auction_created", columnList = "auction_id,created_at"),
                @Index(name = "idx_auction_history_type_created", columnList = "event_type,created_at")
        })
public class AuctionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auction_id", nullable = false)
    private Auction auction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bid_id")
    private Bid bid;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winner_id")
    private AuctionWinner winner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_id")
    private ApplicationUser actor;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 30)
    private AuctionHistoryType eventType;

    @Column(precision = 12, scale = 2)
    private BigDecimal amount;

    @Size(max = 1000)
    @Column(length = 1000)
    private String details;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Auction getAuction() { return auction; }
    public void setAuction(Auction auction) { this.auction = auction; }
    public Bid getBid() { return bid; }
    public void setBid(Bid bid) { this.bid = bid; }
    public AuctionWinner getWinner() { return winner; }
    public void setWinner(AuctionWinner winner) { this.winner = winner; }
    public ApplicationUser getActor() { return actor; }
    public void setActor(ApplicationUser actor) { this.actor = actor; }
    public AuctionHistoryType getEventType() { return eventType; }
    public void setEventType(AuctionHistoryType eventType) { this.eventType = eventType; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getDetails() { return details; }
    public void setDetails(String details) { this.details = details; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
