package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.AuctionHistory;
import com.example.demo.Entity.Bid;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.AuctionWinnerRepository;
import com.example.demo.Repository.BidRepository;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.AuctionForm;
import com.example.demo.dto.ProductForm;
import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.BidStatus;
import com.example.demo.enums.ListingType;
import com.example.demo.enums.ProductStatus;
import com.example.demo.enums.Role;
import com.example.demo.enums.SaleMode;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class AuctionService {

    private static final Set<AuctionStatus> RUNNING_STATUSES =
            EnumSet.of(AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE);
    private static final Set<BidStatus> ACTIVE_BID_STATUSES =
            EnumSet.of(BidStatus.VALID, BidStatus.OUTBID, BidStatus.WINNING);
    private static final int CATCH_UP_BATCH_SIZE = 100;

    private final AuctionRepository auctionRepository;
    private final ProductRepository productRepository;
    private final ProductListingDetailsRepository listingDetailsRepository;
    private final CategoryRepository categoryRepository;
    private final BidRepository bidRepository;
    private final AuctionWinnerRepository winnerRepository;
    private final AuctionHistoryRepository historyRepository;
    private final ApplicationUserRepository userRepository;
    private final ProductService productService;
    private final StockService stockService;
    private final FileStorageService fileStorageService;
    private final AuditService auditService;
    private final Clock clock;

    public AuctionService(AuctionRepository auctionRepository,
                          ProductRepository productRepository,
                          ProductListingDetailsRepository listingDetailsRepository,
                          CategoryRepository categoryRepository,
                          BidRepository bidRepository,
                          AuctionWinnerRepository winnerRepository,
                          AuctionHistoryRepository historyRepository,
                          ApplicationUserRepository userRepository,
                          ProductService productService,
                          StockService stockService,
                          FileStorageService fileStorageService,
                          AuditService auditService,
                          Clock auctionClock) {
        this.auctionRepository = auctionRepository;
        this.productRepository = productRepository;
        this.listingDetailsRepository = listingDetailsRepository;
        this.categoryRepository = categoryRepository;
        this.bidRepository = bidRepository;
        this.winnerRepository = winnerRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
        this.productService = productService;
        this.stockService = stockService;
        this.fileStorageService = fileStorageService;
        this.auditService = auditService;
        this.clock = auctionClock;
    }

    @Transactional
    public Auction createAuction(Long productId, BigDecimal startingPrice, BigDecimal reservePrice,
                                 BigDecimal minIncrement, BigDecimal buyNowPrice,
                                 LocalDateTime startTime, LocalDateTime endTime, String username) {
        ApplicationUser actor = requireStaff(username);
        Product product = lockProduct(productId);
        validateAuctionProduct(product);
        return persistAuction(product, startingPrice, reservePrice, minIncrement,
                buyNowPrice, startTime, endTime, actor);
    }

    @Transactional
    public Auction createAuctionWithNewItem(AuctionForm form, MultipartFile image, String username) {
        ApplicationUser actor = requireStaff(username);
        validateItemFields(form);
        if (image == null || image.isEmpty()) {
            throw new AuctionRuleException("Please upload an item image");
        }
        validateAuctionValues(form.getStartingPrice(), form.getReservePrice(), form.getMinIncrement(),
                form.getBuyNowPrice(), form.getStartTime(), form.getEndTime(), LocalDateTime.now(clock));

        ProductForm productForm = new ProductForm();
        productForm.setName(form.getItemName().trim());
        productForm.setSku("AUC-" + UUID.randomUUID().toString().replace("-", ""));
        productForm.setCategoryId(form.getCategoryId());
        productForm.setDescription(form.getDescription().trim());
        productForm.setSellingPrice(form.getStartingPrice());
        productForm.setCostPrice(BigDecimal.ZERO);
        productForm.setMinStockAlert(1);
        productForm.setStatus(ProductStatus.INACTIVE);

        Product product = productService.create(productForm, image, username);
        String imageUrl = product.getImages().stream()
                .findFirst().map(ProductImage::getImageUrl).orElse(null);
        registerImageCleanup(imageUrl, List.of());

        ProductListingDetails details = new ProductListingDetails();
        details.setProduct(product);
        details.setListingType(ListingType.NEW);
        details.setSaleMode(SaleMode.AUCTION);
        listingDetailsRepository.save(details);

        stockService.recordAuctionOpeningStock(product.getId(), username);
        Product stockedProduct = lockProduct(product.getId());
        validateAuctionProduct(stockedProduct);
        return persistAuction(stockedProduct, form.getStartingPrice(), form.getReservePrice(),
                form.getMinIncrement(), form.getBuyNowPrice(), form.getStartTime(), form.getEndTime(), actor);
    }

    private Auction persistAuction(Product product, BigDecimal startingPrice, BigDecimal reservePrice,
                                   BigDecimal minIncrement, BigDecimal buyNowPrice,
                                   LocalDateTime startTime, LocalDateTime endTime, ApplicationUser actor) {
        LocalDateTime now = LocalDateTime.now(clock);
        validateAuctionValues(startingPrice, reservePrice, minIncrement, buyNowPrice, startTime, endTime, now);
        if (!auctionRepository.findByProductIdAndStatusIn(product.getId(), RUNNING_STATUSES).isEmpty()) {
            throw new AuctionRuleException("This product already has a scheduled or active auction");
        }

        Auction auction = new Auction();
        auction.setProduct(product);
        auction.setStartingPrice(startingPrice);
        auction.setReservePrice(reservePrice);
        auction.setMinIncrement(minIncrement);
        auction.setBuyNowPrice(buyNowPrice);
        auction.setCurrentPrice(startingPrice);
        auction.setStartTime(startTime);
        auction.setEndTime(endTime);
        auction.setOriginalEndTime(endTime);
        auction.setCreatedBy(actor);
        auction.setStatus(startTime.isAfter(now) ? AuctionStatus.SCHEDULED : AuctionStatus.ACTIVE);
        Auction saved = auctionRepository.save(auction);

        record(saved, null, actor, AuctionHistoryType.AUCTION_CREATED, startingPrice,
                "Auction created");
        auditService.log(actor.getUsername(), "AUCTION_CREATED", "Auction", saved.getId(),
                "Auction created for product " + product.getId());
        return saved;
    }

    @Transactional
    public Auction editScheduledAuction(Long auctionId, BigDecimal startingPrice, BigDecimal reservePrice,
                                        BigDecimal minIncrement, BigDecimal buyNowPrice,
                                        LocalDateTime startTime, LocalDateTime endTime, String username) {
        ApplicationUser actor = requireStaff(username);
        Auction auction = lockAuction(auctionId);
        if (auction.getStatus() != AuctionStatus.SCHEDULED) {
            throw new AuctionRuleException("Only a scheduled auction can be edited");
        }
        Product product = lockProduct(auction.getProduct().getId());
        validateAuctionProduct(product);
        LocalDateTime now = LocalDateTime.now(clock);
        validateAuctionValues(startingPrice, reservePrice, minIncrement, buyNowPrice, startTime, endTime, now);
        if (bidRepository.existsByAuctionId(auctionId)
                && auction.getStartingPrice().compareTo(startingPrice) != 0) {
            throw new AuctionRuleException("Starting price cannot be changed after bids have been placed");
        }

        auction.setStartingPrice(startingPrice);
        auction.setReservePrice(reservePrice);
        auction.setMinIncrement(minIncrement);
        auction.setBuyNowPrice(buyNowPrice);
        auction.setCurrentPrice(startingPrice);
        auction.setStartTime(startTime);
        auction.setEndTime(endTime);
        auction.setOriginalEndTime(endTime);
        Auction saved = auctionRepository.save(auction);

        record(saved, null, actor, AuctionHistoryType.AUCTION_EDITED, startingPrice,
                "Scheduled auction edited");
        auditService.log(actor.getUsername(), "AUCTION_EDITED", "Auction", saved.getId(),
                "Scheduled auction details updated");
        return saved;
    }

    @Transactional
    public Auction editScheduledAuction(Long auctionId, AuctionForm form,
                                        MultipartFile image, String username) {
        ApplicationUser actor = requireStaff(username);
        validateItemFields(form);
        Auction auction = lockAuction(auctionId);
        if (auction.getStatus() != AuctionStatus.SCHEDULED) {
            throw new AuctionRuleException("Only a scheduled auction can be edited");
        }
        Product product = lockProduct(auction.getProduct().getId());
        validateAuctionProduct(product);
        LocalDateTime now = LocalDateTime.now(clock);
        validateAuctionValues(form.getStartingPrice(), form.getReservePrice(), form.getMinIncrement(),
                form.getBuyNowPrice(), form.getStartTime(), form.getEndTime(), now);
        if (bidRepository.existsByAuctionId(auctionId)
                && auction.getStartingPrice().compareTo(form.getStartingPrice()) != 0) {
            throw new AuctionRuleException("Starting price cannot be changed after bids have been placed");
        }

        var category = categoryRepository.findById(form.getCategoryId())
                .orElseThrow(() -> new AuctionRuleException("Please choose a valid category"));
        product.setName(form.getItemName().trim());
        product.setDescription(form.getDescription().trim());
        product.setCategory(category);
        product.setSellingPrice(form.getStartingPrice());
        product.setStatus(ProductStatus.INACTIVE);
        updateItemImage(product, image);
        productRepository.saveAndFlush(product);

        auction.setStartingPrice(form.getStartingPrice());
        auction.setReservePrice(form.getReservePrice());
        auction.setMinIncrement(form.getMinIncrement());
        auction.setBuyNowPrice(form.getBuyNowPrice());
        auction.setCurrentPrice(form.getStartingPrice());
        auction.setStartTime(form.getStartTime());
        auction.setEndTime(form.getEndTime());
        auction.setOriginalEndTime(form.getEndTime());
        Auction saved = auctionRepository.save(auction);
        record(saved, null, actor, AuctionHistoryType.AUCTION_EDITED, form.getStartingPrice(),
                "Scheduled auction and item details edited");
        auditService.log(username, "AUCTION_EDITED", "Auction", auctionId,
                "Scheduled auction and item details updated");
        return saved;
    }

    @Transactional
    public void deleteUnbidAuction(Long auctionId, String username) {
        ApplicationUser actor = requireStaff(username);
        Auction auction = lockAuction(auctionId);
        if (bidRepository.existsByAuctionId(auctionId) || winnerRepository.existsByAuctionId(auctionId)) {
            throw new AuctionRuleException(
                    "An auction cannot be deleted after a bid or winner exists. Cancel it instead.");
        }
        historyRepository.deleteByAuctionId(auctionId);
        auctionRepository.delete(auction);
        auditService.log(actor.getUsername(), "AUCTION_DELETED", "Auction", auctionId,
                "Auction deleted; product and inventory were retained");
    }

    @Transactional
    public void cancelAuction(Long auctionId, String reason, String username) {
        ApplicationUser actor = requireStaff(username);
        if (reason == null || reason.isBlank()) {
            throw new AuctionRuleException("A cancellation reason is required");
        }
        String cleanReason = reason.trim();
        if (cleanReason.length() > 500) {
            throw new AuctionRuleException("Cancellation reason must be at most 500 characters");
        }

        Auction auction = lockAuction(auctionId);
        if (!RUNNING_STATUSES.contains(auction.getStatus())) {
            throw new AuctionRuleException("Only a scheduled or active auction can be cancelled");
        }
        List<Bid> bids = bidRepository.findByAuctionIdAndStatusInOrderByAmountDescPlacedAtAsc(
                auctionId, ACTIVE_BID_STATUSES);
        if (!bids.isEmpty() && actor.getRole() != Role.ADMIN) {
            throw new UnauthorizedAuctionActionException(
                    "Only an administrator can cancel an auction after it has received bids");
        }

        auction.setStatus(AuctionStatus.CANCELLED);
        for (Bid bid : bids) {
            bid.setStatus(BidStatus.CANCELLED);
        }
        auctionRepository.save(auction);
        bidRepository.saveAll(bids);
        record(auction, null, actor, AuctionHistoryType.AUCTION_CANCELLED, null, cleanReason);
        auditService.log(actor.getUsername(), "AUCTION_CANCELLED", "Auction", auctionId, cleanReason);
    }

    @Transactional
    public void activateScheduledAuctionIfDue(Long auctionId) {
        Auction auction = lockAuction(auctionId);
        if (auction.getStatus() != AuctionStatus.SCHEDULED
                || auction.getStartTime().isAfter(LocalDateTime.now(clock))) {
            return;
        }
        if (!auction.getEndTime().isAfter(LocalDateTime.now(clock))) {
            auction.setStatus(AuctionStatus.ENDED);
            record(auction, null, null, AuctionHistoryType.AUCTION_ENDED, null,
                    "Auction elapsed before it could start");
            auditService.log("system", "AUCTION_ENDED", "Auction", auction.getId(),
                    "Auction elapsed before it could start");
        } else {
            auction.setStatus(AuctionStatus.ACTIVE);
            record(auction, null, null, AuctionHistoryType.AUCTION_STARTED, null,
                    "Scheduled auction started");
            auditService.log("system", "AUCTION_STARTED", "Auction", auction.getId(),
                    "Scheduled auction started");
        }
        auctionRepository.save(auction);
    }

    @Transactional
    public void activateDueScheduledAuctions() {
        LocalDateTime now = LocalDateTime.now(clock);
        while (true) {
            List<Long> dueIds = auctionRepository.findIdsDueToStart(
                    AuctionStatus.SCHEDULED, now, PageRequest.of(0, CATCH_UP_BATCH_SIZE));
            if (dueIds.isEmpty()) {
                return;
            }
            dueIds.forEach(this::activateScheduledAuctionIfDue);
        }
    }

    @Transactional(readOnly = true)
    public Auction findAuction(Long auctionId) {
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
    }

    private Product lockProduct(Long productId) {
        if (productId == null) {
            throw new AuctionRuleException("Please choose a product");
        }
        return productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new AuctionNotFoundException("Product not found"));
    }

    private Auction lockAuction(Long auctionId) {
        return auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
    }

    private ApplicationUser requireStaff(String username) {
        ApplicationUser actor = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new UnauthorizedAuctionActionException("Account not found"));
        if (!actor.isEnabled() || (actor.getRole() != Role.ADMIN && actor.getRole() != Role.STAFF)) {
            throw new UnauthorizedAuctionActionException("Only administrators and staff can manage auctions");
        }
        return actor;
    }

    private void validateAuctionProduct(Product product) {
        if (product.getStatus() != ProductStatus.INACTIVE) {
            throw new AuctionRuleException(
                    "Set the product to Inactive in the normal shop before creating an auction");
        }
        if (product.getStockQuantity() < 1) {
            throw new AuctionRuleException("The product must have stock before it can be auctioned");
        }
        ProductListingDetails details = listingDetailsRepository.findByProductId(product.getId())
                .orElseThrow(() -> new AuctionRuleException(
                        "Set the product sale mode to Auction before creating an auction"));
        if (details.getSaleMode() != SaleMode.AUCTION) {
            throw new AuctionRuleException("The product sale mode must be Auction");
        }
    }

    private static void validateItemFields(AuctionForm form) {
        if (form == null || form.getItemName() == null || form.getItemName().isBlank()) {
            throw new AuctionRuleException("Item name is required");
        }
        if (form.getDescription() == null || form.getDescription().isBlank()) {
            throw new AuctionRuleException("Description is required");
        }
        if (form.getCategoryId() == null) {
            throw new AuctionRuleException("Please choose a category");
        }
    }

    private void updateItemImage(Product product, MultipartFile image) {
        if (image == null || image.isEmpty()) {
            return;
        }
        String newImageUrl = fileStorageService.storeProductImage(image);
        List<String> oldImageUrls = product.getImages().stream()
                .map(ProductImage::getImageUrl).toList();
        product.getImages().clear();
        ProductImage productImage = new ProductImage();
        productImage.setProduct(product);
        productImage.setImageUrl(newImageUrl);
        productImage.setMainImage(true);
        product.getImages().add(productImage);
        registerImageCleanup(newImageUrl, oldImageUrls);
    }

    private void registerImageCleanup(String imageToDeleteOnRollback, List<String> imagesToDeleteOnCommit) {
        if (imageToDeleteOnRollback == null) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            fileStorageService.delete(imageToDeleteOnRollback);
            throw new IllegalStateException("Auction item image cleanup requires an active transaction");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_COMMITTED) {
                    imagesToDeleteOnCommit.forEach(fileStorageService::delete);
                } else {
                    fileStorageService.delete(imageToDeleteOnRollback);
                }
            }
        });
    }

    private static void validateAuctionValues(BigDecimal startingPrice, BigDecimal reservePrice,
                                              BigDecimal minIncrement, BigDecimal buyNowPrice,
                                              LocalDateTime startTime, LocalDateTime endTime,
                                              LocalDateTime now) {
        validateMoney(startingPrice, "Starting price", true);
        validateMoney(minIncrement, "Minimum increment", true);
        if (reservePrice != null) {
            validateMoney(reservePrice, "Reserve price", false);
            if (reservePrice.compareTo(startingPrice) < 0) {
                throw new AuctionRuleException("Reserve price cannot be below the starting price");
            }
        }
        if (buyNowPrice != null) {
            validateMoney(buyNowPrice, "Buy-now price", true);
            if (buyNowPrice.compareTo(startingPrice) <= 0) {
                throw new AuctionRuleException("Buy-now price must be greater than the starting price");
            }
            if (reservePrice != null && buyNowPrice.compareTo(reservePrice) < 0) {
                throw new AuctionRuleException("Buy-now price cannot be below the reserve price");
            }
        }
        if (startTime == null || endTime == null) {
            throw new AuctionRuleException("Start and end times are required");
        }
        if (!endTime.isAfter(startTime)) {
            throw new AuctionRuleException("End time must be after start time");
        }
        if (startTime.isBefore(now)) {
            throw new AuctionRuleException("Auction start time must be now or in the future");
        }
        Duration duration = Duration.between(startTime, endTime);
        if (duration.compareTo(Duration.ofHours(1)) < 0) {
            throw new AuctionRuleException("Auction must run for at least one hour");
        }
        if (duration.compareTo(Duration.ofDays(30)) > 0) {
            throw new AuctionRuleException("Auction cannot run for more than 30 days");
        }
    }

    static void validateMoney(BigDecimal value, String label, boolean strictlyPositive) {
        if (value == null || (strictlyPositive ? value.signum() <= 0 : value.signum() < 0)) {
            throw new AuctionRuleException(label + (strictlyPositive
                    ? " must be greater than zero" : " cannot be negative"));
        }
        if (value.scale() > 2) {
            throw new AuctionRuleException(label + " can have at most two decimal places");
        }
    }

    static void record(Auction auction, Bid bid, ApplicationUser actor,
                       AuctionHistoryType type, BigDecimal amount, String details,
                       AuctionHistoryRepository historyRepository) {
        AuctionHistory history = new AuctionHistory();
        history.setAuction(auction);
        history.setBid(bid);
        history.setActor(actor);
        history.setEventType(type);
        history.setAmount(amount);
        history.setDetails(details);
        historyRepository.save(history);
    }

    private void record(Auction auction, Bid bid, ApplicationUser actor,
                        AuctionHistoryType type, BigDecimal amount, String details) {
        record(auction, bid, actor, type, amount, details, historyRepository);
    }
}
