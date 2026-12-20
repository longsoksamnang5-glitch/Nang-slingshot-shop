package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.AuctionHistory;
import com.example.demo.Entity.AuctionWinner;
import com.example.demo.Entity.Bid;
import com.example.demo.Entity.ProductImage;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.AuctionWinnerRepository;
import com.example.demo.Repository.BidRepository;
import com.example.demo.Repository.ProductImageRepository;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.AuctionWinnerStatus;
import com.example.demo.enums.BidStatus;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.SaleMode;
import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.Role;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AuctionQueryService {

    private static final Set<BidStatus> CUSTOMER_BID_STATUSES =
            EnumSet.of(BidStatus.VALID, BidStatus.OUTBID, BidStatus.WINNING, BidStatus.WON);

    private final AuctionRepository auctionRepository;
    private final BidRepository bidRepository;
    private final AuctionWinnerRepository winnerRepository;
    private final AuctionHistoryRepository historyRepository;
    private final ProductListingDetailsRepository listingDetailsRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ApplicationUserRepository userRepository;
    private final Clock clock;

    public AuctionQueryService(AuctionRepository auctionRepository,
                               BidRepository bidRepository,
                               AuctionWinnerRepository winnerRepository,
                               AuctionHistoryRepository historyRepository,
                               ProductListingDetailsRepository listingDetailsRepository,
                               ProductRepository productRepository,
                               ProductImageRepository productImageRepository,
                               ApplicationUserRepository userRepository,
                               Clock auctionClock) {
        this.auctionRepository = auctionRepository;
        this.bidRepository = bidRepository;
        this.winnerRepository = winnerRepository;
        this.historyRepository = historyRepository;
        this.listingDetailsRepository = listingDetailsRepository;
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.userRepository = userRepository;
        this.clock = auctionClock;
    }

    @Transactional(readOnly = true)
    public Page<AuctionApiDtos.AuctionCard> browse(String tab, Long categoryId, ConditionGrade grade,
                                                   BigDecimal minPrice, BigDecimal maxPrice,
                                                   String sort, int page, int size) {
        String normalizedTab = normalizeTab(tab);
        validateFilters(categoryId, minPrice, maxPrice);
        LocalDateTime now = LocalDateTime.now(clock);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize(size), browseSort(sort));
        Page<Auction> results = auctionRepository.searchPublic(
                normalizedTab, now, now.minusDays(7), categoryId == null ? 0L : categoryId,
                grade, minPrice, maxPrice, pageable);
        return cards(results);
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.AuctionDetail publicDetail(Long auctionId) {
        Auction auction = getDetailed(auctionId);
        ensurePublic(auction);
        ProductListingDetails details = listingDetailsRepository.findByProductId(auction.getProduct().getId())
                .orElse(null);
        List<String> imageUrls = auction.getProduct().getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed()
                        .thenComparing(ProductImage::getId))
                .map(ProductImage::getImageUrl)
                .toList();
        List<AuctionApiDtos.PublicBid> bids = bidRepository
                .findByAuctionIdOrderByPlacedAtDescIdDesc(auctionId).stream()
                .limit(50)
                .map(bid -> new AuctionApiDtos.PublicBid(
                        bid.getAmount(), bid.getPlacedAt(), maskName(bidderName(bid))))
                .toList();
        return new AuctionApiDtos.AuctionDetail(
                card(auction, details, mainImage(auction)),
                imageUrls,
                auction.getProduct().getDescription(),
                details == null ? null : details.getConditionNotes(),
                details == null ? null : details.getKnownDefects(),
                details == null ? null : details.getIncludedItems(),
                details == null ? null : details.getYearBought(),
                details == null ? null : details.getOriginalPrice(),
                bids);
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.AuctionLive live(Long auctionId) {
        Auction auction = getDetailed(auctionId);
        ensurePublic(auction);
        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal minNextBid = auction.getBidCount() == 0
                ? auction.getStartingPrice()
                : auction.getCurrentPrice().add(auction.getMinIncrement());
        List<AuctionApiDtos.PublicBid> bids = bidRepository
                .findByAuctionIdOrderByPlacedAtDescIdDesc(auctionId).stream()
                .limit(5)
                .map(bid -> new AuctionApiDtos.PublicBid(
                        bid.getAmount(), bid.getPlacedAt(), maskName(bidderName(bid))))
                .toList();
        return new AuctionApiDtos.AuctionLive(now.atZone(clock.getZone()).toInstant(),
                auction.getEndTime().atZone(clock.getZone()).toInstant(),
                effectiveStatus(auction, now), auction.getCurrentPrice(), minNextBid,
                auction.getBidCount(), bids);
    }

    @Transactional(readOnly = true)
    public Page<AuctionApiDtos.AuctionCard> adminSearch(String keyword, AuctionStatus status,
                                                        int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        Page<Auction> results = auctionRepository.searchAdmin(
                keyword == null ? "" : keyword.trim(), status != null,
                status == null ? AuctionStatus.ACTIVE : status, pageable);
        return cards(results);
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.AuctionAdminDetail adminDetail(Long auctionId) {
        Auction auction = getDetailed(auctionId);
        List<AuctionApiDtos.AdminBid> bids = bidRepository
                .findByAuctionIdOrderByPlacedAtDescIdDesc(auctionId).stream()
                .map(bid -> new AuctionApiDtos.AdminBid(
                        bid.getId(), bidderName(bid), bidderPhone(bid), bid.getAmount(),
                        bid.getPlacedAt(), bid.getStatus(), bid.getSource()))
                .toList();
        List<AuctionHistory> history = historyRepository.findByAuctionIdOrderByCreatedAtAscIdAsc(auctionId);
        String cancelReason = history.stream()
                .filter(row -> row.getEventType() == AuctionHistoryType.AUCTION_CANCELLED)
                .map(AuctionHistory::getDetails)
                .reduce((first, second) -> second)
                .orElse(null);
        List<AuctionApiDtos.AuctionActivity> activity = history.stream()
                .map(row -> new AuctionApiDtos.AuctionActivity(
                        row.getEventType(), row.getCreatedAt(),
                        row.getActor() == null ? "System" : row.getActor().getFullName(),
                        row.getAmount(), row.getDetails()))
                .toList();
        ProductListingDetails details = listingDetailsRepository.findByProductId(auction.getProduct().getId())
                .orElse(null);
        AuctionWinner winner = winnerRepository.findByAuctionId(auctionId).orElse(null);
        return new AuctionApiDtos.AuctionAdminDetail(
                card(auction, details, mainImage(auction)), auction.getStartingPrice(),
                auction.getReservePrice(), auction.getMinIncrement(), auction.getBuyNowPrice(),
                cancelReason, bids, activity, winner == null ? null : winnerView(winner));
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.CustomerBidState customerBidState(Long auctionId, String username) {
        if (username == null) {
            return new AuctionApiDtos.CustomerBidState(false, false, false);
        }
        ApplicationUser user = userRepository.findWithCustomerByUsername(username).orElse(null);
        if (user == null || !user.isEnabled() || user.getRole() != Role.CUSTOMER
                || user.getCustomer() == null) {
            return new AuctionApiDtos.CustomerBidState(false, false, false);
        }
        boolean hasBid = !bidRepository.findByAuctionIdAndBidderIdOrderByAmountDescPlacedAtAsc(
                auctionId, user.getId()).isEmpty();
        Bid leading = bidRepository.findFirstByAuctionIdAndStatusOrderByAmountDescPlacedAtAsc(
                auctionId, BidStatus.WINNING).orElse(null);
        boolean winning = leading != null && leading.getBidder().getId().equals(user.getId());
        return new AuctionApiDtos.CustomerBidState(hasBid, winning, hasBid && !winning);
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.AuctionWinner currentWinner(Long auctionId, String username, boolean staffView) {
        AuctionWinner winner = winnerRepository.findByAuctionId(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Winner not found"));
        if (!staffView && (username == null || !winner.getWinner().getUsername().equals(username))) {
            throw new AuctionNotFoundException("Winner not found");
        }
        return winnerView(winner);
    }

    @Transactional(readOnly = true)
    public List<AuctionApiDtos.AuctionProductOption> auctionProductOptions() {
        List<Product> products = productRepository.findAuctionableProducts(
                SaleMode.AUCTION, EnumSet.of(AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE));
        return products.stream().map(product -> new AuctionApiDtos.AuctionProductOption(
                product.getId(), product.getName(), product.getSku(), product.getCategory().getName(),
                product.getImages().stream()
                        .sorted(Comparator.comparing(ProductImage::isMainImage).reversed())
                        .map(ProductImage::getImageUrl).findFirst().orElse(null),
                product.getStockQuantity())).toList();
    }

    @Transactional(readOnly = true)
    public Page<AuctionApiDtos.MyAuctionActivity> myBids(String username, int page, int size) {
        ApplicationUser user = requireCustomer(username);
        Page<Auction> auctions = bidRepository.findAuctionsByBidderId(
                user.getId(), PageRequest.of(Math.max(page, 0), safeSize(size),
                        Sort.by(Sort.Direction.DESC, "endTime")));
        return auctions.map(auction -> myActivity(auction, user));
    }

    @Transactional(readOnly = true)
    public Page<AuctionApiDtos.AuctionWinner> winners(int page, int size) {
        return winnerRepository.findAllByOrderByCreatedAtDesc(
                        PageRequest.of(Math.max(page, 0), safeSize(size)))
                .map(this::winnerView);
    }

    @Transactional(readOnly = true)
    public Page<AuctionApiDtos.AuctionWinner> myWins(String username, int page, int size) {
        ApplicationUser user = requireCustomer(username);
        return winnerRepository.findByWinnerId(user.getId(),
                        PageRequest.of(Math.max(page, 0), safeSize(size)))
                .map(this::winnerView);
    }

    private Page<AuctionApiDtos.AuctionCard> cards(Page<Auction> auctions) {
        if (auctions.isEmpty()) {
            return Page.empty(auctions.getPageable());
        }
        List<Long> productIds = auctions.getContent().stream()
                .map(auction -> auction.getProduct().getId()).distinct().toList();
        Map<Long, ProductListingDetails> detailsByProduct = new HashMap<>();
        listingDetailsRepository.findByProductIdIn(productIds)
                .forEach(details -> detailsByProduct.put(details.getProduct().getId(), details));
        Map<Long, String> imagesByProduct = new HashMap<>();
        productImageRepository.findByProductIdIn(productIds).stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed()
                        .thenComparing(ProductImage::getId))
                .forEach(image -> imagesByProduct.putIfAbsent(
                        image.getProduct().getId(), image.getImageUrl()));
        return auctions.map(auction -> card(auction,
                detailsByProduct.get(auction.getProduct().getId()),
                imagesByProduct.get(auction.getProduct().getId())));
    }

    private AuctionApiDtos.AuctionCard card(Auction auction, ProductListingDetails details, String imageUrl) {
        LocalDateTime now = LocalDateTime.now(clock);
        AuctionStatus status = effectiveStatus(auction, now);
        long secondsRemaining = Math.max(0, Duration.between(now, auction.getEndTime()).getSeconds());
        BigDecimal minNextBid = auction.getBidCount() == 0
                ? auction.getStartingPrice()
                : auction.getCurrentPrice().add(auction.getMinIncrement());
        boolean reserveMet = auction.getReservePrice() == null
                || auction.getCurrentPrice().compareTo(auction.getReservePrice()) >= 0;
        return new AuctionApiDtos.AuctionCard(
                auction.getId(), auction.getProduct().getId(), auction.getProduct().getName(), imageUrl,
                auction.getProduct().getCategory().getId(), auction.getProduct().getCategory().getName(),
                details == null ? null : details.getConditionGrade(), auction.getCurrentPrice(),
                auction.getBidCount(), auction.getStartTime(), auction.getEndTime(),
                auction.getEndTime().atZone(clock.getZone()).toInstant(),
                status, secondsRemaining, minNextBid, reserveMet);
    }

    private AuctionApiDtos.MyAuctionActivity myActivity(Auction auction, ApplicationUser user) {
        List<Bid> ownBids = bidRepository.findByAuctionIdAndBidderIdOrderByAmountDescPlacedAtAsc(
                auction.getId(), user.getId());
        BigDecimal highestOwnBid = ownBids.stream()
                .filter(bid -> CUSTOMER_BID_STATUSES.contains(bid.getStatus()))
                .map(Bid::getAmount).max(BigDecimal::compareTo).orElse(BigDecimal.ZERO);
        AuctionWinner winner = winnerRepository.findByAuctionId(auction.getId()).orElse(null);
        Bid leading = bidRepository.findFirstByAuctionIdAndStatusOrderByAmountDescPlacedAtAsc(
                auction.getId(), BidStatus.WINNING).orElse(null);

        String status;
        if (auction.getStatus() == AuctionStatus.CANCELLED) {
            status = "CANCELLED";
        } else if (winner != null && winner.getWinner().getId().equals(user.getId())
                && (winner.getStatus() == AuctionWinnerStatus.PENDING_PAYMENT
                    || winner.getStatus() == AuctionWinnerStatus.PAID)) {
            status = "WON";
        } else if (winner != null && winner.getWinner().getId().equals(user.getId())
                && winner.getStatus() == AuctionWinnerStatus.EXPIRED) {
            status = "LOST";
        } else if (effectiveStatus(auction, LocalDateTime.now(clock)) == AuctionStatus.ENDED
                || auction.getStatus() == AuctionStatus.COMPLETED) {
            status = "LOST";
        } else if (leading != null && leading.getBidder().getId().equals(user.getId())) {
            status = "WINNING";
        } else if (auction.getStartTime().isAfter(LocalDateTime.now(clock))) {
            status = "UPCOMING";
        } else {
            status = "OUTBID";
        }
        return new AuctionApiDtos.MyAuctionActivity(
                auction.getId(), auction.getProduct().getId(), auction.getProduct().getName(),
                highestOwnBid, auction.getCurrentPrice(), status,
                winner == null ? null : winner.getStatus(),
                winner == null ? null : winner.getPaymentDeadline(),
                winner == null || winner.getOrder() == null ? null : winner.getOrder().getOrderNumber());
    }

    private AuctionApiDtos.AuctionWinner winnerView(AuctionWinner winner) {
        return new AuctionApiDtos.AuctionWinner(
                winner.getAuction().getId(), winner.getAuction().getProduct().getName(),
                winner.getWinner().getFullName(),
                winner.getWinner().getCustomer() == null ? null : winner.getWinner().getCustomer().getPhone(),
                winner.getWinningAmount(), winner.getStatus(), winner.getPaymentDeadline(),
                winner.getOrder() == null ? null : winner.getOrder().getId(),
                winner.getOrder() == null ? null : winner.getOrder().getOrderNumber());
    }

    private Auction getDetailed(Long auctionId) {
        return auctionRepository.findDetailedById(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
    }

    private static void ensurePublic(Auction auction) {
        if (auction.getStatus() == AuctionStatus.DRAFT) {
            throw new AuctionNotFoundException("Auction not found");
        }
    }

    private ApplicationUser requireCustomer(String username) {
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new UnauthorizedAuctionActionException("Account not found"));
        if (!user.isEnabled() || user.getCustomer() == null
                || user.getRole() != Role.CUSTOMER) {
            throw new UnauthorizedAuctionActionException("Only a customer account can view this page");
        }
        return user;
    }

    private static AuctionStatus effectiveStatus(Auction auction, LocalDateTime now) {
        if (auction.getStatus() == AuctionStatus.CANCELLED
                || auction.getStatus() == AuctionStatus.COMPLETED
                || auction.getStatus() == AuctionStatus.DRAFT) {
            return auction.getStatus();
        }
        if (!auction.getEndTime().isAfter(now)) {
            return AuctionStatus.ENDED;
        }
        return auction.getStartTime().isAfter(now) ? AuctionStatus.SCHEDULED : AuctionStatus.ACTIVE;
    }

    private static String bidderName(Bid bid) {
        return bid.getBidder().getCustomer() == null
                ? bid.getBidder().getFullName()
                : bid.getBidder().getCustomer().getFullName();
    }

    private static String bidderPhone(Bid bid) {
        return bid.getBidder().getCustomer() == null ? null : bid.getBidder().getCustomer().getPhone();
    }

    private static String maskName(String name) {
        if (name == null || name.isBlank()) {
            return "Customer";
        }
        String clean = name.trim();
        if (clean.length() == 1) {
            return clean + "***";
        }
        return clean.charAt(0) + "***" + clean.charAt(clean.length() - 1);
    }

    private static String mainImage(Auction auction) {
        return auction.getProduct().getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed()
                        .thenComparing(ProductImage::getId))
                .map(ProductImage::getImageUrl)
                .findFirst().orElse(null);
    }

    private static String normalizeTab(String tab) {
        String normalized = tab == null ? "LIVE" : tab.trim().toUpperCase();
        if (!Set.of("LIVE", "UPCOMING", "ENDED").contains(normalized)) {
            throw new AuctionRuleException("Auction tab must be LIVE, UPCOMING, or ENDED");
        }
        return normalized;
    }

    private static Sort browseSort(String sort) {
        return switch (sort == null ? "ending-soonest" : sort.trim().toLowerCase()) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by("id"));
            case "price-low" -> Sort.by(Sort.Direction.ASC, "currentPrice").and(Sort.by("id"));
            case "price-high" -> Sort.by(Sort.Direction.DESC, "currentPrice").and(Sort.by("id"));
            case "ending-soonest" -> Sort.by(Sort.Direction.ASC, "endTime").and(Sort.by("id"));
            default -> throw new AuctionRuleException("Unsupported auction sort option");
        };
    }

    private static int safeSize(int size) {
        return Math.min(Math.max(size, 1), 50);
    }

    private static void validateFilters(Long categoryId, BigDecimal minPrice, BigDecimal maxPrice) {
        if (categoryId != null && categoryId < 1) {
            throw new AuctionRuleException("Category id must be positive");
        }
        if ((minPrice != null && minPrice.signum() < 0)
                || (maxPrice != null && maxPrice.signum() < 0)) {
            throw new AuctionRuleException("Price filters cannot be negative");
        }
        if ((minPrice != null && minPrice.scale() > 2)
                || (maxPrice != null && maxPrice.scale() > 2)) {
            throw new AuctionRuleException("Price filters can have at most two decimal places");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new AuctionRuleException("Minimum price cannot exceed maximum price");
        }
    }
}
