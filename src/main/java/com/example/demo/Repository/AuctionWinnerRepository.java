package com.example.demo.Repository;

import com.example.demo.Entity.AuctionWinner;
import com.example.demo.enums.AuctionWinnerStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AuctionWinnerRepository extends JpaRepository<AuctionWinner, Long> {

    boolean existsByAuctionId(Long auctionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from AuctionWinner w where w.auction.id = :auctionId")
    Optional<AuctionWinner> findByAuctionIdForUpdate(@Param("auctionId") Long auctionId);

    @EntityGraph(attributePaths = {"auction", "auction.product", "winner", "winningBid", "order"})
    Optional<AuctionWinner> findByAuctionId(Long auctionId);

    @EntityGraph(attributePaths = {"auction", "auction.product", "winner", "winningBid", "order"})
    Page<AuctionWinner> findByWinnerId(Long winnerId, Pageable pageable);

    @EntityGraph(attributePaths = {"auction", "auction.product", "winner", "winner.customer", "winningBid", "order"})
    Page<AuctionWinner> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"auction", "auction.product", "winner", "winningBid", "order"})
    List<AuctionWinner> findByStatusAndPaymentDeadlineLessThanEqual(
            AuctionWinnerStatus status, LocalDateTime deadline);

    @Query("""
            select w.auction.id from AuctionWinner w
            where w.status = :status
              and w.paymentDeadline <= :deadline
              and w.order is null
            order by w.paymentDeadline, w.id
            """)
    List<Long> findAuctionIdsDueForExpiry(@Param("status") AuctionWinnerStatus status,
                                          @Param("deadline") LocalDateTime deadline,
                                          Pageable pageable);

    Optional<AuctionWinner> findByOrderId(Long orderId);
}
