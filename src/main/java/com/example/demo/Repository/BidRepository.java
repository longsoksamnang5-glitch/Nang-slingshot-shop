package com.example.demo.Repository;

import com.example.demo.Entity.Bid;
import com.example.demo.Entity.Auction;
import com.example.demo.enums.BidStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BidRepository extends JpaRepository<Bid, Long> {

    @EntityGraph(attributePaths = {"bidder", "bidder.customer"})
    List<Bid> findByAuctionIdOrderByPlacedAtDescIdDesc(Long auctionId);

    @EntityGraph(attributePaths = {"bidder", "bidder.customer"})
    Page<Bid> findByBidderIdOrderByPlacedAtDescIdDesc(Long bidderId, Pageable pageable);

    @EntityGraph(attributePaths = {"auction", "auction.product", "bidder", "bidder.customer"})
    List<Bid> findByBidderIdOrderByPlacedAtDescIdDesc(Long bidderId);

    @EntityGraph(attributePaths = {"product", "product.category"})
    @Query("select distinct b.auction from Bid b where b.bidder.id = :bidderId order by b.auction.endTime desc")
    Page<Auction> findAuctionsByBidderId(@Param("bidderId") Long bidderId, Pageable pageable);

    @EntityGraph(attributePaths = {"auction", "auction.product", "bidder", "bidder.customer"})
    List<Bid> findByAuctionIdAndBidderIdOrderByAmountDescPlacedAtAsc(Long auctionId, Long bidderId);

    List<Bid> findByAuctionIdAndStatusInOrderByAmountDescPlacedAtAsc(
            Long auctionId, Collection<BidStatus> statuses);

    List<Bid> findByAuctionIdAndBidderIdOrderByPlacedAtDesc(Long auctionId, Long bidderId);

    List<Bid> findByAuctionIdAndBidderIdOrderByPlacedAtDescIdDesc(Long auctionId, Long bidderId);

    Optional<Bid> findFirstByAuctionIdAndStatusOrderByAmountDescPlacedAtAsc(
            Long auctionId, BidStatus status);

    long countByAuctionIdAndStatusIn(Long auctionId, Collection<BidStatus> statuses);

    boolean existsByAuctionId(Long auctionId);
}
