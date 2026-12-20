package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Auction;
import com.example.demo.Entity.AuctionHistory;
import com.example.demo.Entity.AuctionWinner;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Payment;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.AuctionHistoryRepository;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.AuctionWinnerRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.AuctionCheckoutRequest;
import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.ShopSettings;
import com.example.demo.enums.AuctionHistoryType;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.AuctionWinnerStatus;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.enums.Role;
import com.example.demo.exception.AuctionNotFoundException;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.UnauthorizedAuctionActionException;
import com.example.demo.exception.WinnerDeadlineExpiredException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class AuctionOrderService {

    private static final String NUMBER_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final AuctionRepository auctionRepository;
    private final AuctionWinnerRepository winnerRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ApplicationUserRepository userRepository;
    private final StockService stockService;
    private final SettingsService settingsService;
    private final AuditService auditService;
    private final AuctionHistoryRepository historyRepository;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public AuctionOrderService(AuctionRepository auctionRepository,
                               AuctionWinnerRepository winnerRepository,
                               ProductRepository productRepository,
                               OrderRepository orderRepository,
                               PaymentRepository paymentRepository,
                               ApplicationUserRepository userRepository,
                               StockService stockService,
                               SettingsService settingsService,
                               AuditService auditService,
                               AuctionHistoryRepository historyRepository,
                               Clock auctionClock) {
        this.auctionRepository = auctionRepository;
        this.winnerRepository = winnerRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.stockService = stockService;
        this.settingsService = settingsService;
        this.auditService = auditService;
        this.historyRepository = historyRepository;
        this.clock = auctionClock;
    }

    @Transactional
    public AuctionApiDtos.PurchaseCreated createWinnerOrder(Long auctionId, AuctionCheckoutRequest request,
                                                            String username, boolean staffOverride) {
        LocalDateTime now = LocalDateTime.now(clock);
        Auction auction = auctionRepository.findByIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionNotFoundException("Auction not found"));
        AuctionWinner winner = winnerRepository.findByAuctionIdForUpdate(auctionId)
                .orElseThrow(() -> new AuctionRuleException("This auction has no assigned winner"));
        ApplicationUser actor = requireActor(username, staffOverride);
        if (!staffOverride && !winner.getWinner().getId().equals(actor.getId())) {
            throw new UnauthorizedAuctionActionException("Only the current winner can complete this purchase");
        }
        if (winner.getStatus() != AuctionWinnerStatus.PENDING_PAYMENT) {
            throw new AuctionRuleException("This winner is not awaiting purchase");
        }
        if (!winner.getPaymentDeadline().isAfter(now)) {
            throw new WinnerDeadlineExpiredException();
        }
        if (winner.getOrder() != null) {
            throw new AuctionRuleException("An order has already been created for this auction");
        }
        if (request == null || request.paymentMethod() == null) {
            throw new AuctionRuleException("Choose a payment method");
        }

        Product product = productRepository.findByIdForUpdate(auction.getProduct().getId())
                .orElseThrow(() -> new AuctionNotFoundException("Auction product not found"));
        if (product.getStatus() != com.example.demo.enums.ProductStatus.INACTIVE) {
            throw new AuctionRuleException("The auction product must remain inactive in the normal shop");
        }
        if (product.getStockQuantity() < 1) {
            throw new AuctionRuleException("The auction item is no longer in stock");
        }
        ApplicationUser customerUser = winner.getWinner();
        if (!customerUser.isEnabled() || customerUser.getRole() != Role.CUSTOMER
                || customerUser.getCustomer() == null) {
            throw new AuctionRuleException("The winner's customer profile is unavailable");
        }
        String address = cleanRequired(request.shippingAddress(), "Shipping address is required");
        String phone = cleanRequired(request.contactPhone(), "Phone number is required");
        String note = clean(request.note());
        if (address.length() > 500 || phone.length() > 30 || (note != null && note.length() > 500)) {
            throw new AuctionRuleException("Shipping information exceeds the allowed length");
        }

        ShopSettings settings = settingsService.get();
        BigDecimal shippingFee = settings.shippingFee();
        if (settings.freeShippingOver() != null && settings.freeShippingOver().signum() > 0
                && winner.getWinningAmount().compareTo(settings.freeShippingOver()) >= 0) {
            shippingFee = BigDecimal.ZERO.setScale(2);
        }

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomer(customerUser.getCustomer());
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentMethod(request.paymentMethod());
        order.setShippingAddress(address);
        order.setContactPhone(phone);
        order.setNote(note);
        order.setShippingFee(shippingFee);

        OrderItem item = new OrderItem();
        item.setProduct(product);
        item.setProductName(product.getName());
        item.setUnitPrice(winner.getWinningAmount());
        item.setUnitCost(product.getCostPrice());
        item.setQuantity(1);
        item.calculateLineTotal();
        order.addItem(item);
        order.recalculateTotals();
        orderRepository.saveAndFlush(order);

        stockService.deductForOrder(order, username);
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setMethod(order.getPaymentMethod());
        payment.setStatus(PaymentStatus.UNPAID);
        paymentRepository.save(payment);

        winner.setOrder(order);
        winnerRepository.save(winner);
        AuctionHistory history = new AuctionHistory();
        history.setAuction(auction);
        history.setWinner(winner);
        history.setActor(actor);
        history.setEventType(AuctionHistoryType.WINNER_ORDER_CREATED);
        history.setAmount(winner.getWinningAmount());
        history.setDetails("Winning order " + order.getOrderNumber() + " created");
        historyRepository.save(history);
        auditService.log(username, "AUCTION_WINNER_ORDER_CREATED", "Auction", auctionId,
                "Order " + order.getOrderNumber() + " created for winning amount "
                        + winner.getWinningAmount().toPlainString());
        return new AuctionApiDtos.PurchaseCreated(
                order.getId(), order.getOrderNumber(), order.getTotalAmount(), order.getStatus().name());
    }

    private ApplicationUser requireActor(String username, boolean staffOverride) {
        ApplicationUser actor = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new UnauthorizedAuctionActionException("Account not found"));
        if (!actor.isEnabled()) {
            throw new UnauthorizedAuctionActionException("This account is disabled");
        }
        if (staffOverride) {
            if (actor.getRole() != Role.ADMIN && actor.getRole() != Role.STAFF) {
                throw new UnauthorizedAuctionActionException("Only administrators and staff can create this order");
            }
        } else if (actor.getRole() != Role.CUSTOMER || actor.getCustomer() == null) {
            throw new UnauthorizedAuctionActionException("Only the winning customer can complete this purchase");
        }
        return actor;
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now(clock).format(DateTimeFormatter.BASIC_ISO_DATE);
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder candidate = new StringBuilder("ORD-").append(datePart).append('-');
            for (int i = 0; i < 6; i++) {
                candidate.append(NUMBER_CHARS.charAt(random.nextInt(NUMBER_CHARS.length())));
            }
            if (!orderRepository.existsByOrderNumber(candidate.toString())) {
                return candidate.toString();
            }
        }
        throw new AuctionRuleException("Could not generate an order number. Please try again.");
    }

    private static String cleanRequired(String value, String message) {
        String clean = clean(value);
        if (clean == null) {
            throw new AuctionRuleException(message);
        }
        return clean;
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
