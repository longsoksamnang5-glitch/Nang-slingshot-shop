package com.example.demo.Repository;

import com.example.demo.Entity.AuctionHistory;
import com.example.demo.enums.AuctionHistoryType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AuctionHistoryRepository extends JpaRepository<AuctionHistory, Long> {

    @EntityGraph(attributePaths = {"bid", "bid.bidder", "winner", "actor"})
    List<AuctionHistory> findByAuctionIdOrderByCreatedAtAscIdAsc(Long auctionId);

    List<AuctionHistory> findByAuctionIdAndEventTypeIn(Long auctionId,
                                                       Collection<AuctionHistoryType> eventTypes);

    void deleteByAuctionId(Long auctionId);
}
