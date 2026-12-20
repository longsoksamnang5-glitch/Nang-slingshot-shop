package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.AuctionHistory;
import com.example.demo.Entity.AuctionWinner;
import com.example.demo.Entity.Bid;
import com.example.demo.Entity.Payment;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.AuctionWinnerRepository;
import com.example.demo.Repository.BidRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.AuctionWinnerStatus;
import com.example.demo.enums.BidStatus;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.enums.Role;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import com.example.demo.exception.WinnerDeadlineExpiredException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class WinnerService {

    private static final int CATCH_UP_BATCH_SIZE = 100;
    private static final Set<BidStatus> ELIGIBLE_BID_STATUSES =
            EnumSet.of(BidStatus.VALID, BidStatus.OUTBID, BidStatus.WINNING);
    private static final Set<AuctionHistoryType> WINNER_ASSIGNMENT_EVENTS =
            EnumSet.of(AuctionHistoryType.WINNER_ASSIGNED, AuctionHistoryType.WINNER_PROMOTED);

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionWinnerRepository winnerRepository;
    private final AuctionHistoryRepository historyRepository;
    private final ApplicationUserRepository userRepository;
    private final PaymentRepository paymentRepository;
    private final AuditService auditService;
    private final Clock clock;
    private final int paymentHours;

    public WinnerService(AuctionRepository auctionRepository,
                         BidRepository bidRepository,
                         AuctionWinnerRepository winnerRepository,
                         AuctionHistoryRepository historyRepository,
                         ApplicationUserRepository userRepository,
                         PaymentRepository paymentRepository,
                         AuditService auditService,
                         Clock auctionClock,
                         @Value("${app.auction.payment-hours:48}") int paymentHours) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.winnerRepository = winnerRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.paymentRepository = paymentRepository;
        this.auditService = auditService;
        this.clock = auctionClock;
        this.paymentHours = paymentHours;
    }

    @Transactional
    public boolean closeAuction(Long auctionId) {
        Auction auction = lockAuction(auctionId);
        LocalDateTime now = LocalDateTime.now(clock);
        if (auction.getStatus() != AuctionStatus.ACTIVE || auction.getEndTime().isAfter(now)) {
            return false;
        }
        Optional<AuctionWinner> existingWinner = winnerRepository.findByAuctionIdForUpdate(auctionId);
        if (existingWinner.isPresent()) {
            auction.setStatus(AuctionStatus.ENDED);
            auctionRepository.save(auction);
            return false;
        }

        List<Bid> bids = bidRepository.findByAuctionIdAndStatusInOrderByAmountDescPlacedAtAsc(
                auctionId, ELIGIBLE_BID_STATUSES);
        Bid highest = bids.stream()
                .filter(bid -> eligibleBidder(bid.getBidder()))
                .findFirst().orElse(null);
        auction.setStatus(AuctionStatus.ENDED);
        if (highest == null) {
            auctionRepository.save(auction);
            record(auction, null, null, AuctionHistoryType.AUCTION_ENDED, null, "No valid bids");
            auditService.log("system", "AUCTION_ENDED", "Auction", auctionId, "No valid bids");
            return true;
        }
        if (auction.getReservePrice() != null
                && highest.getAmount().compareTo(auction.getReservePrice()) < 0) {
            auctionRepository.save(auction);
            record(auction, highest, null, AuctionHistoryType.AUCTION_ENDED,
                    highest.getAmount(), "Reserve not met");
            auditService.log("system", "AUCTION_ENDED", "Auction", auctionId, "Reserve not met");
            return true;
        }

        highest.setStatus(BidStatus.WON);
        bidRepository.save(highest);
        AuctionWinner winner = new AuctionWinner();
        winner.setAuction(auction);
        winner.setWinningBid(highest);
        winner.setWinner(highest.getBidder());
        winner.setWinningAmount(highest.getAmount());
        winner.setStatus(AuctionWinnerStatus.PENDING_PAYMENT);
        winner.setPaymentDeadline(now.plusHours(paymentHours));
        AuctionWinner savedWinner = winnerRepository.save(winner);
        auctionRepository.save(auction);
        record(auction, highest, null, AuctionHistoryType.WINNER_ASSIGNED,
                highest.getAmount(), "Winner assigned", savedWinner);
        auditService.log("system", "WINNER_ASSIGNED", "Auction", auctionId,
                "Winner " + highest.getBidder().getUsername() + " assigned");
        return true;
    }

    @Transactional
    public void closeDueAuctions() {
        LocalDateTime now = LocalDateTime.now(clock);
        while (true) {
            List<Long> dueIds = auctionRepository.findIdsDueToEnd(
                    AuctionStatus.ACTIVE, now, PageRequest.of(0, CATCH_UP_BATCH_SIZE));
            if (dueIds.isEmpty()) {
                return;
            }
            dueIds.forEach(this::closeAuction);
        }
    }

    @Transactional
    public boolean closeIfDue(Long auctionId) {
        return closeAuction(auctionId);
    }

    @Transactional
    public void expireIfDue(Long auctionId) {
        expireWinnerIfDue(auctionId, LocalDateTime.now(clock));
    }

    @Transactional
    public void expireDueWinners() {
        LocalDateTime now = LocalDateTime.now(clock);
        while (true) {
            List<Long> dueAuctionIds = winnerRepository.findAuctionIdsDueForExpiry(
                    AuctionWinnerStatus.PENDING_PAYMENT, now, PageRequest.of(0, CATCH_UP_BATCH_SIZE));
            if (dueAuctionIds.isEmpty()) {
                return;
            }
            dueAuctionIds.forEach(auctionId -> expireWinnerIfDue(auctionId, now));
        }
    }

    @Transactional
    public void expireWinnerIfDue(Long auctionId, LocalDateTime now) {
        Auction auction = lockAuction(auctionId);
        AuctionWinner winner = winnerRepository.findByAuctionIdForUpdate(auctionId).orElse(null);
        if (winner == null || winner.getStatus() != AuctionWinnerStatus.PENDING_PAYMENT
                || winner.getPaymentDeadline().isAfter(now) || winner.getOrder() != null) {
            return;
        }

        Bid forfeitedBid = winner.getWinningBid();
        forfeitedBid.setStatus(BidStatus.FORFEITED);
        bidRepository.save(forfeitedBid);
        record(auction, forfeitedBid, null, AuctionHistoryType.WINNER_EXPIRED,
                winner.getWinningAmount(), "Winner deadline expired", winner);
        auditService.log("system", "WINNER_EXPIRED", "Auction", auctionId,
                "Winner deadline expired");

        Set<Long> previousWinners = previousWinnerIds(auctionId);
        previousWinners.add(winner.getWinner().getId());
        Bid nextBid = nextEligibleBid(auctionId, previousWinners);
        if (nextBid == null) {
            winner.setStatus(AuctionWinnerStatus.EXPIRED);
            winnerRepository.save(winner);
            return;
        }

        nextBid.setStatus(BidStatus.WON);
        bidRepository.save(nextBid);
        winner.setWinningBid(nextBid);
        winner.setWinner(nextBid.getBidder());
        winner.setWinningAmount(nextBid.getAmount());
        winner.setStatus(AuctionWinnerStatus.PENDING_PAYMENT);
        winner.setPaymentDeadline(now.plusHours(paymentHours));
        winner.setPaidAt(null);
        winner.setOrder(null);
        winnerRepository.save(winner);
        record(auction, nextBid, null, AuctionHistoryType.WINNER_PROMOTED,
                nextBid.getAmount(), "Promoted after prior winner expired", winner);
        auditService.log("system", "WINNER_PROMOTED", "Auction", auctionId,
                "Next eligible bidder promoted");
    }

    @Transactional
    public void markPaid(Long auctionId, String username) {
        Auction auction = lockAuction(auctionId);
        AuctionWinner winner = winnerRepository.findByAuctionIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionRuleException("This auction has no assigned winner"));
        if (winner.getWinner() == null || !winner.getWinner().getUsername().equals(username)) {
            throw new UnauthorizedAuctionActionException("Only the current winner can complete this purchase");
        }
        if (winner.getStatus() == AuctionWinnerStatus.EXPIRED
                || !winner.getPaymentDeadline().isAfter(LocalDateTime.now(clock))) {
            throw new WinnerDeadlineExpiredException();
        }
        if (winner.getStatus() != AuctionWinnerStatus.PENDING_PAYMENT) {
            throw new AuctionRuleException("This winner is not awaiting payment");
        }
        if (winner.getOrder() == null) {
            throw new AuctionRuleException("Complete the purchase before marking the winner paid");
        }

        Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(winner.getOrder().getId())
                .orElseThrow(() -> new AuctionRuleException("Payment record not found"));
        if (payment.getStatus() != PaymentStatus.PAID) {
            throw new AuctionRuleException("The linked order payment has not been completed");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        winner.setStatus(AuctionWinnerStatus.PAID);
        winner.setPaidAt(now);
        auction.setStatus(AuctionStatus.COMPLETED);
        winnerRepository.save(winner);
        auctionRepository.save(auction);
        record(auction, winner.getWinningBid(), winner.getWinner(),
                AuctionHistoryType.WINNER_PAID, winner.getWinningAmount(),
                "Winner payment completed", winner);
        auditService.log(username, "WINNER_PAID", "Auction", auctionId,
                "Winning order " + winner.getOrder().getOrderNumber() + " paid");
    }

    private Auction lockAuction(Long auctionId) {
        return auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
    }

    private boolean eligibleBidder(ApplicationUser bidder) {
        return bidder != null && bidder.isEnabled() && bidder.getRole() == Role.CUSTOMER
                && bidder.getCustomer() != null;
    }

    private Set<Long> previousWinnerIds(Long auctionId) {
        Set<Long> ids = new HashSet<>();
        historyRepository.findByAuctionIdAndEventTypeIn(auctionId, WINNER_ASSIGNMENT_EVENTS)
                .stream()
                .map(AuctionHistory::getBid)
                .filter(bid -> bid != null && bid.getBidder() != null)
                .map(bid -> bid.getBidder().getId())
                .forEach(ids::add);
        return ids;
    }

    private Bid nextEligibleBid(Long auctionId, Set<Long> excludedBidderIds) {
        List<Bid> candidates = bidRepository.findByAuctionIdAndStatusInOrderByAmountDescPlacedAtAsc(
                auctionId, EnumSet.of(BidStatus.OUTBID, BidStatus.VALID, BidStatus.WINNING));
        return candidates.stream()
                .filter(bid -> !excludedBidderIds.contains(bid.getBidder().getId()))
                .filter(bid -> eligibleBidder(bid.getBidder()))
                .findFirst().orElse(null);
    }

    private void record(Auction auction, Bid bid, ApplicationUser actor,
                        AuctionHistoryType type, BigDecimal amount, String details) {
        record(auction, bid, actor, type, amount, details, null);
    }

    private void record(Auction auction, Bid bid, ApplicationUser actor,
                        AuctionHistoryType type, BigDecimal amount, String details,
                        AuctionWinner winner) {
        AuctionHistory history = new AuctionHistory();
        history.setAuction(auction);
        history.setBid(bid);
        history.setWinner(winner);
        history.setActor(actor);
        history.setEventType(type);
        history.setAmount(amount);
        history.setDetails(details);
        historyRepository.save(history);
    }
}
