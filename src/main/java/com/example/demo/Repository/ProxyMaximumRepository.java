package com.example.demo.Repository;

import com.example.demo.Entity.ProxyMaximum;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProxyMaximumRepository extends JpaRepository<ProxyMaximum, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from ProxyMaximum p
            where p.auction.id = :auctionId and p.bidder.id = :bidderId
            """)
    Optional<ProxyMaximum> findByAuctionIdAndBidderIdForUpdate(
            @Param("auctionId") Long auctionId, @Param("bidderId") Long bidderId);

    @EntityGraph(attributePaths = "bidder")
    List<ProxyMaximum> findByAuctionIdOrderByMaxAmountDescCreatedAtAscIdAsc(Long auctionId);
}
