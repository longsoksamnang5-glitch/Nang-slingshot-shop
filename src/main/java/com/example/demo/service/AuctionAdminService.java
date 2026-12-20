package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.AuctionHistory;
import com.example.demo.Entity.Bid;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.BidRepository;
import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.BidStatus;
import com.example.demo.enums.Role;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class AuctionAdminService {

    private static final Set<BidStatus> ACTIVE_BID_STATUSES =
            EnumSet.of(BidStatus.VALID, BidStatus.OUTBID, BidStatus.WINNING);

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionHistoryRepository historyRepository;
    private final ApplicationUserRepository userRepository;
    private final AuditService auditService;

    public AuctionAdminService(AuctionRepository auctionRepository,
                               BidRepository bidRepository,
                               AuctionHistoryRepository historyRepository,
                               ApplicationUserRepository userRepository,
                               AuditService auditService) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional
    public void voidBid(Long auctionId, Long bidId, String reason, String username) {
        ApplicationUser actor = requireStaff(username);
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new AuctionRuleException("A reason of at most 500 characters is required");
        }
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
        if (auction.getStatus() != AuctionStatus.ACTIVE) {
            throw new AuctionRuleException("Only a bid on an active auction can be voided");
        }
        Bid bid = bidRepository.findById(bidId)
                .orElseThrow(() -> new AuctionNotFoundException("Bid not found"));
        if (!bid.getAuction().getId().equals(auctionId)
                || !ACTIVE_BID_STATUSES.contains(bid.getStatus())) {
            throw new AuctionRuleException("This bid cannot be voided");
        }

        boolean wasWinning = bid.getStatus() == BidStatus.WINNING;
        bid.setStatus(BidStatus.VOIDED);
        bid.setVoidReason(reason.trim());
        bidRepository.save(bid);
        auction.setBidCount(Math.max(0, auction.getBidCount() - 1));

        if (wasWinning) {
            List<Bid> remaining = bidRepository.findByAuctionIdAndStatusInOrderByAmountDescPlacedAtAsc(
                    auctionId, ACTIVE_BID_STATUSES);
            Bid next = remaining.stream().filter(candidate -> !candidate.getId().equals(bidId))
                    .findFirst().orElse(null);
            if (next == null) {
                auction.setCurrentPrice(auction.getStartingPrice());
            } else {
                next.setStatus(BidStatus.WINNING);
                bidRepository.save(next);
                auction.setCurrentPrice(next.getAmount());
            }
        }
        auctionRepository.save(auction);

        AuctionHistory history = new AuctionHistory();
        history.setAuction(auction);
        history.setBid(bid);
        history.setActor(actor);
        history.setEventType(AuctionHistoryType.BID_VOIDED);
        history.setAmount(bid.getAmount());
        history.setDetails(reason.trim());
        historyRepository.save(history);
        auditService.log(username, "BID_VOIDED", "Auction", auctionId,
                "Bid " + bidId + " voided: " + reason.trim());
    }

    private ApplicationUser requireStaff(String username) {
        ApplicationUser actor = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new UnauthorizedAuctionActionException("Account not found"));
        if (!actor.isEnabled() || (actor.getRole() != Role.ADMIN && actor.getRole() != Role.STAFF)) {
            throw new UnauthorizedAuctionActionException("Only administrators and staff can manage auctions");
        }
        return actor;
    }
}
