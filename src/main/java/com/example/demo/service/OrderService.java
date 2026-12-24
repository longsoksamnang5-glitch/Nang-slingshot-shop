package com.example.demo.service;

import com.example.demo.dto.*;
import com.example.demo.Entity.*;
import com.example.demo.enums.*;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class OrderService {

    /** The order workflow. Delivered and Cancelled are final. */
    private static final Map<OrderStatus, List<OrderStatus>> TRANSITIONS = Map.of(
            OrderStatus.PENDING, List.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, List.of(OrderStatus.PROCESSING, OrderStatus.CANCELLED),
            OrderStatus.PROCESSING, List.of(OrderStatus.SHIPPED, OrderStatus.CANCELLED),
            OrderStatus.SHIPPED, List.of(OrderStatus.DELIVERED, OrderStatus.CANCELLED),
            OrderStatus.DELIVERED, List.of(),
            OrderStatus.CANCELLED, List.of());

    private static final String NUMBER_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int MAX_LINE_QUANTITY = 100_000;

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final StockService stockService;
    private final AuditService auditService;
    private final SecureRandom random = new SecureRandom();

    public OrderService(OrderRepository orderRepository,
                        PaymentRepository paymentRepository,
                        ProductRepository productRepository,
                        CustomerRepository customerRepository,
                        StockService stockService,
                        AuditService auditService) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.stockService = stockService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------- helpers for pages

    public static String label(OrderStatus status) {
        String name = status.name();
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }

    public String getDeductAtLabel() {
        return label(OrderStatus.PENDING);
    }

    public static List<OrderStatus> allowedNext(OrderStatus current) {
        return TRANSITIONS.get(current);
    }

    @Transactional(readOnly = true)
    public List<OrderProductOption> productOptions() {
        return productRepository.findByStatusOrderByNameAsc(ProductStatus.ACTIVE).stream()
                .map(p -> new OrderProductOption(p.getId(), p.getName(), p.getSku(),
                        p.getStockQuantity(), p.getSellingPrice()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Customer> customers() {
        return customerRepository.findAll(Sort.by("fullName"));
    }

    // ------------------------------------------------------------------- read

    @Transactional(readOnly = true)
    public Page<OrderListItem> search(String keyword, OrderStatus status, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        boolean filterStatus = status != null;
        OrderStatus statusValue = filterStatus ? status : OrderStatus.PENDING;

        Pageable pageable = PageRequest.of(Math.max(page, 0), size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Order> result = orderRepository.search(kw, filterStatus, statusValue, pageable);

        Map<Long, PaymentStatus> paymentStatuses = new HashMap<>();
        List<Long> ids = result.getContent().stream().map(Order::getId).toList();
        if (!ids.isEmpty()) {
            for (Object[] row : paymentRepository.findStatusesByOrderIds(ids)) {
                paymentStatuses.putIfAbsent((Long) row[0], (PaymentStatus) row[1]);
            }
        }

        return result.map(o -> new OrderListItem(
                o.getId(), o.getOrderNumber(),
                o.getCustomer().getFullName(), o.getCustomer().getPhone(),
                o.getItems().stream().mapToInt(OrderItem::getQuantity).sum(),
                o.getTotalAmount(), o.getStatus(), o.getPaymentMethod(),
                paymentStatuses.getOrDefault(o.getId(), PaymentStatus.UNPAID),
                o.getCreatedAt()));
    }

    @Transactional(readOnly = true)
    public OrderDetail getDetail(Long id) {
        Order o = orderRepository.findDetailById(id)
                .orElseThrow(() -> new BusinessException("Order not found"));
        Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(id).orElse(null);
        PaymentStatus paymentStatus = payment == null ? PaymentStatus.UNPAID : payment.getStatus();

        List<OrderItemView> items = o.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getId))
                .map(i -> new OrderItemView(i.getProduct().getId(), i.getProductName(),
                        i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                .toList();

        return new OrderDetail(
                o.getId(), o.getOrderNumber(), o.getStatus(), o.getCreatedAt(), o.getUpdatedAt(),
                o.getCustomer().getFullName(), o.getCustomer().getPhone(), o.getCustomer().getEmail(),
                o.getShippingAddress(), o.getContactPhone(), o.getNote(),
                o.getShippingLatitude(), o.getShippingLongitude(),
                o.getPaymentMethod(), paymentStatus, payment == null ? null : payment.getPaidAt(),
                o.getSubtotal(), o.getShippingFee(), o.getTotalAmount(),
                o.isStockDeducted(),
                paymentStatus == PaymentStatus.UNPAID && o.getStatus() != OrderStatus.CANCELLED,
                items, actionsFor(o, paymentStatus));
    }

    private List<OrderAction> actionsFor(Order o, PaymentStatus paymentStatus) {
        List<OrderAction> actions = new ArrayList<>();
        for (OrderStatus next : allowedNext(o.getStatus())) {
            actions.add(new OrderAction(next, actionLabel(next), next == OrderStatus.CANCELLED,
                    confirmText(o, next, paymentStatus)));
        }
        return actions;
    }

    private static String actionLabel(OrderStatus next) {
        return switch (next) {
            case CONFIRMED -> "Confirm order";
            case PROCESSING -> "Start processing";
            case SHIPPED -> "Mark as shipped";
            case DELIVERED -> "Mark as delivered";
            case CANCELLED -> "Cancel order";
            default -> label(next);
        };
    }

    private String confirmText(Order o, OrderStatus next, PaymentStatus paymentStatus) {
        if (next == OrderStatus.CANCELLED) {
            String text = o.isStockDeducted()
                    ? "The order will be cancelled and its stock returned to the shelf."
                    : "The order will be cancelled.";
            if (paymentStatus == PaymentStatus.PAID) {
                text += " Its payment will be marked as refunded.";
            }
            return text;
        }
        if (!o.isStockDeducted() && next == OrderStatus.CONFIRMED) {
            return "Stock will be deducted for this order. Continue?";
        }
        return "Change the order status to " + label(next) + "?";
    }

    // ----------------------------------------------------------------- create

    /** Order created by an admin or staff member (the "New order" page). */
    @Transactional
    public Order createAdminOrder(OrderForm form, String username) {
        Customer customer = resolveCustomer(form);

        List<OrderLine> lines = new ArrayList<>();
        for (OrderLineForm row : form.getLines()) {
            if (row == null) {
                continue;
            }
            if (row.getProductId() == null) {
                if (row.getQuantity() != null) {
                    throw new BusinessException("Choose a product for every row that has a quantity");
                }
                continue;   // empty row
            }
            lines.add(new OrderLine(row.getProductId(), row.getQuantity() == null ? 0 : row.getQuantity()));
        }

        return createOrder(customer, lines, form.getShippingFee(), form.getPaymentMethod(),
                form.getShippingAddress(), form.getContactPhone(), form.getNote(), username);
    }

    /**
     * Creates a Pending order, deducts its stock, and creates an Unpaid payment in one transaction.
     * Prices and costs are copied from the products at this moment.
     * The customer checkout (Step 10) uses this same method.
     */
    @Transactional
    public Order createOrder(Customer customer, List<OrderLine> requested, BigDecimal shippingFee,
                             PaymentMethod method, String shippingAddress, String contactPhone,
                             String note, String username) {
        return createOrder(customer, requested, shippingFee, method, shippingAddress, contactPhone,
                note, null, null, username);
    }

    @Transactional
    public Order createOrder(Customer customer, List<OrderLine> requested, BigDecimal shippingFee,
                             PaymentMethod method, String shippingAddress, String contactPhone,
                             String note, BigDecimal shippingLatitude, BigDecimal shippingLongitude,
                             String username) {
        if (requested == null || requested.isEmpty()) {
            throw new BusinessException("Add at least one product to the order");
        }
        if ((shippingLatitude == null) != (shippingLongitude == null)) {
            throw new BusinessException("Latitude and longitude must be provided together");
        }
        if (shippingLatitude != null
                && (shippingLatitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || shippingLatitude.compareTo(BigDecimal.valueOf(90)) > 0
                || shippingLongitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || shippingLongitude.compareTo(BigDecimal.valueOf(180)) > 0)) {
            throw new BusinessException("Shipping coordinates are outside the valid range");
        }
        BigDecimal fee = shippingFee == null ? BigDecimal.ZERO : shippingFee;
        if (fee.signum() < 0) {
            throw new BusinessException("Shipping fee cannot be negative");
        }

        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderLine line : requested) {
            if (line.quantity() < 1 || line.quantity() > MAX_LINE_QUANTITY) {
                throw new BusinessException("Quantity must be between 1 and " + MAX_LINE_QUANTITY);
            }
            int merged = quantities.merge(line.productId(), line.quantity(), Integer::sum);
            if (merged > MAX_LINE_QUANTITY) {
                throw new BusinessException("Quantity must be at most " + MAX_LINE_QUANTITY + " per product");
            }
        }

        Map<Long, Product> products = stockService.lockAndValidateNewOrder(quantities);

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomer(customer);
        order.setStatus(OrderStatus.PENDING);
        order.setPaymentMethod(method);
        order.setShippingFee(fee);
        order.setShippingAddress(firstNonBlank(shippingAddress, customer.getAddress()));
        order.setContactPhone(firstNonBlank(contactPhone, customer.getPhone()));
        order.setNote(blankToNull(note));
        order.setShippingLatitude(shippingLatitude);
        order.setShippingLongitude(shippingLongitude);

        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            Product p = products.get(entry.getKey());
            if (p == null) {
                throw new BusinessException("A selected product no longer exists");
            }
            OrderItem item = new OrderItem();
            item.setProduct(p);
            item.setProductName(p.getName());
            item.setUnitPrice(p.getSellingPrice());
            item.setUnitCost(p.getCostPrice());
            item.setQuantity(entry.getValue());
            item.calculateLineTotal();
            order.addItem(item);
        }
        order.recalculateTotals();
        if (customer.getId() == null) {
            customer = customerRepository.save(customer);
            order.setCustomer(customer);
        }
        orderRepository.save(order);
        stockService.deductForOrder(order, username);
        paymentRepository.save(newPayment(order));

        auditService.log(username, "ORDER_CREATED", "Order", order.getId(),
                order.getOrderNumber() + " total " + order.getTotalAmount());
        return order;
    }

    private Customer resolveCustomer(OrderForm form) {
        if (form.getCustomerId() != null) {
            return customerRepository.findById(form.getCustomerId())
                    .orElseThrow(() -> new BusinessException("Customer not found"));
        }
        String name = blankToNull(form.getNewCustomerName());
        String phone = blankToNull(form.getNewCustomerPhone());
        if (name == null || phone == null) {
            throw new BusinessException("Choose a customer, or enter the name and phone of a new customer");
        }
        Customer customer = new Customer();
        customer.setFullName(name);
        customer.setPhone(phone);
        customer.setAddress(blankToNull(form.getShippingAddress()));
        return customer;
    }

    // ----------------------------------------------------------- status change

    /**
     * Moves the order along the workflow.
     * The order row is locked, so a second click or a second admin cannot repeat the change.
     * The stock change, the payment change and the new status are saved together or not at all.
     */
    @Transactional
    public OrderStatusResult updateStatus(Long id, OrderStatus target, String username) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException("Order not found"));

        OrderStatus current = order.getStatus();
        if (!allowedNext(current).contains(target)) {
            throw new BusinessException("An order that is " + label(current)
                    + " cannot be changed to " + label(target));
        }

        boolean deductedBefore = order.isStockDeducted();
        boolean refundRequired = false;

        if (target == OrderStatus.CANCELLED) {
            stockService.restoreForOrder(order, username);   // does nothing if nothing was deducted
            Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(id).orElse(null);
            if (payment != null && payment.getStatus() == PaymentStatus.PAID) {
                payment.setStatus(PaymentStatus.REFUNDED);
                paymentRepository.save(payment);
                refundRequired = true;
            }
        } else if (!order.isStockDeducted()) {
            // Legacy Pending orders (created before deduct-at-create) are reserved on their first advance.
            stockService.deductForOrder(order, username);
        }

        order.setStatus(target);
        orderRepository.save(order);

        boolean deductedNow = !deductedBefore && order.isStockDeducted();
        boolean restoredNow = deductedBefore && !order.isStockDeducted();

        auditService.log(username, "ORDER_STATUS", "Order", id,
                order.getOrderNumber() + " " + label(current) + " -> " + label(target)
                        + (deductedNow ? " (stock deducted)" : "")
                        + (restoredNow ? " (stock restored)" : ""));

        return new OrderStatusResult(order.getOrderNumber(), current, target,
                deductedNow, restoredNow, refundRequired);
    }

    // ----------------------------------------------------------------- payment

    @Transactional
    public void markPaid(Long id, String username) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException("Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessException("A cancelled order cannot be paid");
        }
        Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(id)
                .orElseGet(() -> newPayment(order));
        if (payment.getStatus() == PaymentStatus.PAID) {
            throw new BusinessException("This order is already marked as paid");
        }
        payment.setStatus(PaymentStatus.PAID);
        payment.setPaidAt(LocalDateTime.now());
        paymentRepository.save(payment);

        auditService.log(username, "ORDER_PAID", "Order", id,
                order.getOrderNumber() + " paid " + payment.getAmount());
    }

    // ----------------------------------------------------------------- helpers

    private static Payment newPayment(Order order) {
        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmount(order.getTotalAmount());
        payment.setMethod(order.getPaymentMethod());
        payment.setStatus(PaymentStatus.UNPAID);
        return payment;
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder("ORD-").append(datePart).append('-');
            for (int i = 0; i < 6; i++) {
                sb.append(NUMBER_CHARS.charAt(random.nextInt(NUMBER_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!orderRepository.existsByOrderNumber(candidate)) {
                return candidate;
            }
        }
        throw new BusinessException("Could not generate an order number. Please try again.");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String firstNonBlank(String first, String second) {
        String a = blankToNull(first);
        return a != null ? a : blankToNull(second);
    }
        /**
     * A customer may only cancel an order that is still Pending.
     * The order row is locked first, so an admin confirming it at the same moment cannot be overridden.
     */
    @Transactional
    public OrderStatusResult cancelPendingOrder(Long id, String username) {
        Order order = orderRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException("Order not found"));
        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BusinessException("Order " + order.getOrderNumber() + " is already "
                    + label(order.getStatus()) + " and can no longer be cancelled online. Please contact us.");
        }
        return updateStatus(id, OrderStatus.CANCELLED, username);
    }
}