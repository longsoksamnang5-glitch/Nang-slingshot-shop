package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.AuctionHistory;
import com.example.demo.Entity.Bid;
import com.example.demo.Entity.ProxyMaximum;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.BidRepository;
import com.example.demo.Repository.ProxyMaximumRepository;
import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.BidSource;
import com.example.demo.enums.BidStatus;
import com.example.demo.enums.Role;
import com.example.demo.exception.AuctionNotActiveException;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.BidTooLowException;
import com.example.demo.exception.SelfBidNotAllowedException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class BiddingService {

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final ProxyMaximumRepository proxyMaximumRepository;
    private final AuctionHistoryRepository historyRepository;
    private final ApplicationUserRepository userRepository;
    private final AuditService auditService;
    private final Clock clock;
    private final int maximumBidMultiplier;
    private final int extensionWindowMinutes;
    private final int extendByMinutes;
    private final int maximumExtensionMinutes;
    private final int maximumExtensionCount;

    public BiddingService(AuctionRepository auctionRepository,
                          BidRepository bidRepository,
                          ProxyMaximumRepository proxyMaximumRepository,
                          AuctionHistoryRepository historyRepository,
                          ApplicationUserRepository userRepository,
                          AuditService auditService,
                          Clock auctionClock,
                          @Value("${app.auction.max-bid-multiplier:100}") int maximumBidMultiplier,
                          @Value("${app.auction.extend-window-minutes:2}") int extensionWindowMinutes,
                          @Value("${app.auction.extend-by-minutes:2}") int extendByMinutes,
                          @Value("${app.auction.max-extension-minutes:60}") int maximumExtensionMinutes,
                          @Value("${app.auction.max-extension-count:10}") int maximumExtensionCount) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.proxyMaximumRepository = proxyMaximumRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.clock = auctionClock;
        this.maximumBidMultiplier = maximumBidMultiplier;
        this.extensionWindowMinutes = extensionWindowMinutes;
        this.extendByMinutes = extendByMinutes;
        this.maximumExtensionMinutes = maximumExtensionMinutes;
        this.maximumExtensionCount = maximumExtensionCount;
    }

    @Transactional
    public BidResult placeManualBid(Long auctionId, String username, BigDecimal amount) {
        LocalDateTime now = LocalDateTime.now(clock);
        Auction auction = lockAuction(auctionId);
        ApplicationUser bidder = requireCustomer(username);
        ensureOpen(auction, now);
        validateBidAmount(amount, auction);
        enforceRateLimit(auctionId, bidder.getId(), now);

        Bid current = currentWinningBid(auctionId).orElse(null);
        if (current != null && current.getBidder().getId().equals(bidder.getId())) {
            throw new SelfBidNotAllowedException();
        }
        BigDecimal minimum = minimumNextBid(auction);
        if (amount.compareTo(minimum) < 0) {
            throw new BidTooLowException(minimum);
        }

        Bid placed = createLeadingBid(auction, bidder, amount, BidSource.MANUAL, now);
        ProxyMaximum proxy = bestProxyExcept(auctionId, bidder.getId());
        if (proxy != null && proxy.getMaxAmount().compareTo(amount) >= 0) {
            BigDecimal responseAmount = proxy.getMaxAmount().compareTo(amount) == 0
                    ? amount
                    : amount.add(auction.getMinIncrement()).min(proxy.getMaxAmount());
            createLeadingBid(auction, proxy.getBidder(), responseAmount, BidSource.PROXY, now);
        }

        applyAntiSniping(auction, now);
        auctionRepository.save(auction);
        return result(auction, placed, bidder);
    }

    @Transactional
    public BidResult setProxyMaximum(Long auctionId, String username, BigDecimal maximum) {
        LocalDateTime now = LocalDateTime.now(clock);
        Auction auction = lockAuction(auctionId);
        ApplicationUser bidder = requireCustomer(username);
        ensureOpen(auction, now);
        validateBidAmount(maximum, auction);
        enforceRateLimit(auctionId, bidder.getId(), now);

        BigDecimal minimum = minimumNextBid(auction);
        if (maximum.compareTo(minimum) < 0) {
            throw new BidTooLowException(minimum);
        }

        Optional<ProxyMaximum> existingMaximum =
                proxyMaximumRepository.findByAuctionIdAndBidderIdForUpdate(auctionId, bidder.getId());
        if (existingMaximum.isPresent()
                && maximum.compareTo(existingMaximum.get().getMaxAmount()) <= 0) {
            throw new AuctionRuleException("A proxy maximum can only be increased");
        }

        Bid current = currentWinningBid(auctionId).orElse(null);
        ProxyMaximum proxy = existingMaximum.orElseGet(() -> {
            ProxyMaximum created = new ProxyMaximum();
            created.setAuction(auction);
            created.setBidder(bidder);
            return created;
        });
        proxy.setMaxAmount(maximum);
        proxy = proxyMaximumRepository.save(proxy);

        Bid placed;
        if (current == null) {
            placed = createLeadingBid(auction, bidder, auction.getStartingPrice(), BidSource.PROXY, now);
        } else if (current.getBidder().getId().equals(bidder.getId())) {
            placed = current;
        } else {
            ProxyMaximum incumbentProxy = proxyMaximumRepository
                    .findByAuctionIdOrderByMaxAmountDescCreatedAtAscIdAsc(auctionId).stream()
                    .filter(candidate -> !candidate.getBidder().getId().equals(bidder.getId()))
                    .findFirst().orElse(null);
            BigDecimal incumbentMaximum = incumbentProxy == null
                    ? current.getAmount() : incumbentProxy.getMaxAmount();
            int comparison = maximum.compareTo(incumbentMaximum);
            boolean candidateWinsTie = comparison == 0 && proxyPrecedes(proxy, incumbentProxy);

            if (comparison > 0 || candidateWinsTie) {
                BigDecimal actualAmount = comparison == 0
                        ? maximum
                        : incumbentMaximum.add(auction.getMinIncrement()).max(minimum).min(maximum);
                placed = createLeadingBid(auction, bidder, actualAmount, BidSource.PROXY, now);
            } else {
                Bid challengerBid = createLeadingBid(
                        auction, bidder, minimum.min(maximum), BidSource.PROXY, now);
                BigDecimal responseAmount = comparison == 0
                        ? maximum
                        : maximum.add(auction.getMinIncrement()).min(incumbentMaximum);
                createLeadingBid(auction, current.getBidder(), responseAmount, BidSource.PROXY, now);
                placed = challengerBid;
            }
        }

        applyAntiSniping(auction, now);
        auctionRepository.save(auction);
        auditService.log(bidder.getUsername(), "PROXY_MAXIMUM_SET", "Auction", auctionId,
                "Proxy bid submitted; maximum is private");
        return result(auction, placed, bidder);
    }

    private Auction lockAuction(Long auctionId) {
        return auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
    }

    private ApplicationUser requireCustomer(String username) {
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new UnauthorizedAuctionActionException("Account not found"));
        if (!user.isEnabled() || user.getRole() != Role.CUSTOMER || user.getCustomer() == null) {
            throw new UnauthorizedAuctionActionException(
                    "Only an enabled customer with a customer profile can bid");
        }
        return user;
    }

    private static void ensureOpen(Auction auction, LocalDateTime now) {
        if (auction.getStatus() != AuctionStatus.ACTIVE
                || auction.getStartTime().isAfter(now)
                || !auction.getEndTime().isAfter(now)) {
            throw new AuctionNotActiveException("This auction is not active");
        }
    }

    private void enforceRateLimit(Long auctionId, Long bidderId, LocalDateTime now) {
        List<Bid> recent = bidRepository.findByAuctionIdAndBidderIdOrderByPlacedAtDescIdDesc(
                auctionId, bidderId);
        if (!recent.isEmpty()
                && Duration.between(recent.get(0).getPlacedAt(), now).compareTo(Duration.ofSeconds(2)) < 0) {
            throw new AuctionRuleException("Please wait before placing another bid");
        }
    }

    private static void validateBidAmount(BigDecimal amount, Auction auction) {
        AuctionService.validateMoney(amount, "Bid amount", true);
        BigDecimal maximum = auction.getStartingPrice().multiply(BigDecimal.valueOf(100));
        if (amount.compareTo(maximum) > 0) {
            throw new AuctionRuleException("Bid cannot exceed 100 times the starting price");
        }
    }

    private Optional<Bid> currentWinningBid(Long auctionId) {
        return bidRepository.findFirstByAuctionIdAndStatusOrderByAmountDescPlacedAtAsc(
                auctionId, BidStatus.WINNING);
    }

    private static BigDecimal minimumNextBid(Auction auction) {
        if (auction.getBidCount() == 0) {
            return auction.getStartingPrice();
        }
        return auction.getCurrentPrice().add(auction.getMinIncrement());
    }

    private ProxyMaximum bestProxyExcept(Long auctionId, Long bidderId) {
        return proxyMaximumRepository.findByAuctionIdOrderByMaxAmountDescCreatedAtAscIdAsc(auctionId).stream()
                .filter(proxy -> !proxy.getBidder().getId().equals(bidderId))
                .findFirst().orElse(null);
    }

    private static boolean proxyPrecedes(ProxyMaximum candidate, ProxyMaximum incumbent) {
        if (incumbent == null || candidate.getCreatedAt() == null) {
            return false;
        }
        if (incumbent.getCreatedAt() == null) {
            return true;
        }
        int createdOrder = candidate.getCreatedAt().compareTo(incumbent.getCreatedAt());
        if (createdOrder != 0) {
            return createdOrder < 0;
        }
        return candidate.getId() != null && incumbent.getId() != null
                && candidate.getId() < incumbent.getId();
    }

    private Bid createLeadingBid(Auction auction, ApplicationUser bidder, BigDecimal amount,
                                 BidSource source, LocalDateTime now) {
        currentWinningBid(auction.getId()).ifPresent(previous -> {
            previous.setStatus(BidStatus.OUTBID);
            bidRepository.save(previous);
            historyRepository.save(history(auction, previous, bidder, AuctionHistoryType.BID_OUTBID,
                    previous.getAmount()));
        });
        Bid bid = new Bid();
        bid.setAuction(auction);
        bid.setBidder(bidder);
        bid.setAmount(amount);
        bid.setPlacedAt(now);
        bid.setStatus(BidStatus.WINNING);
        bid.setSource(source);
        Bid saved = bidRepository.save(bid);
        auction.setCurrentPrice(amount);
        auction.setBidCount(auction.getBidCount() + 1);
        historyRepository.save(history(auction, saved, bidder, AuctionHistoryType.BID_PLACED, amount));
        auditService.log(bidder.getUsername(), "BID_PLACED", "Auction", auction.getId(),
                (source == BidSource.PROXY ? "Proxy bid " : "Manual bid ") + amount.toPlainString());
        return saved;
    }

    private void applyAntiSniping(Auction auction, LocalDateTime now) {
        if (extensionWindowMinutes <= 0 || extendByMinutes <= 0 || maximumExtensionMinutes <= 0
                || maximumExtensionCount <= 0 || auction.getExtensionCount() >= maximumExtensionCount
                || auction.getOriginalEndTime() == null) {
            return;
        }
        if (now.isBefore(auction.getEndTime().minusMinutes(extensionWindowMinutes))) {
            return;
        }
        LocalDateTime extensionLimit = auction.getOriginalEndTime().plusMinutes(maximumExtensionMinutes);
        LocalDateTime proposedEnd = auction.getEndTime().plusMinutes(extendByMinutes);
        if (proposedEnd.isAfter(extensionLimit)) {
            proposedEnd = extensionLimit;
        }
        if (proposedEnd.isAfter(auction.getEndTime())) {
            auction.setEndTime(proposedEnd);
            auction.setExtensionCount(auction.getExtensionCount() + 1);
        }
    }

    private BidResult result(Auction auction, Bid submitted, ApplicationUser bidder) {
        Bid current = currentWinningBid(auction.getId()).orElse(submitted);
        BigDecimal minimum = auction.getBidCount() == 0
                ? auction.getStartingPrice()
                : auction.getCurrentPrice().add(auction.getMinIncrement());
        boolean leading = current.getBidder().getId().equals(bidder.getId());
        return new BidResult(auction.getId(), submitted.getId(), current.getId(),
                auction.getCurrentPrice(), minimum, auction.getBidCount(), auction.getEndTime(), leading);
    }

    private AuctionHistory history(Auction auction, Bid bid, ApplicationUser actor,
                                   AuctionHistoryType type, BigDecimal amount) {
        AuctionHistory history = new AuctionHistory();
        history.setAuction(auction);
        history.setBid(bid);
        history.setActor(actor);
        history.setEventType(type);
        history.setAmount(amount);
        return history;
    }

    public record BidResult(Long auctionId, Long submittedBidId, Long leadingBidId,
                            BigDecimal currentPrice, BigDecimal minNextBid, long bidCount,
                            LocalDateTime endTime, boolean submittedBidIsWinning) {}
}
