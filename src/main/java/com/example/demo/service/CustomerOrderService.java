package com.example.demo.service;

import com.example.demo.dto.*;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Payment;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.OrderFeedbackRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything a logged-in customer does with orders. Every method works on the caller's own orders only. */
@Service
public class CustomerOrderService {

    private final ApplicationUserRepository userRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderService orderService;
    private final OrderFeedbackRepository feedbackRepository;

    public CustomerOrderService(ApplicationUserRepository userRepository,
                                OrderRepository orderRepository,
                                PaymentRepository paymentRepository,
                                OrderService orderService,
                                OrderFeedbackRepository feedbackRepository) {
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.orderService = orderService;
        this.feedbackRepository = feedbackRepository;
    }

    public static String methodLabel(PaymentMethod method) {
        return switch (method) {
            case CASH_ON_DELIVERY -> "Cash on delivery";
            case BANK_TRANSFER -> "Bank transfer";
            case ABA_PAY -> "ABA Pay";
        };
    }

    private static int step(OrderStatus status) {
        return switch (status) {
            case PENDING -> 0;
            case CONFIRMED -> 1;
            case PROCESSING -> 2;
            case SHIPPED -> 3;
            case DELIVERED -> 4;
            case CANCELLED -> -1;
        };
    }

    // ---------------------------------------------------------------- profile

    @Transactional(readOnly = true)
    public CustomerProfile profile(String username) {
        Customer c = currentCustomer(username);
        return new CustomerProfile(c.getFullName(), c.getPhone(), c.getEmail(), c.getAddress());
    }

    // --------------------------------------------------------------- checkout

    /** Creates the order for the logged-in customer. Returns the order number. */
    @Transactional
    public String placeOrder(String username, CheckoutForm form, List<OrderLine> lines, BigDecimal shippingFee) {
        Customer customer = currentCustomer(username);

        Order order = orderService.createOrder(customer, lines, shippingFee, form.getPaymentMethod(),
                form.getShippingAddress(), form.getContactPhone(), form.getNote(),
                form.getLatitude(), form.getLongitude(), username);

        // Remember the address for next time when the profile has none
        if (customer.getAddress() == null || customer.getAddress().isBlank()) {
            customer.setAddress(form.getShippingAddress().trim());
        }
        return order.getOrderNumber();
    }

    // -------------------------------------------------------------- my orders

    @Transactional(readOnly = true)
    public Page<MyOrderListItem> myOrders(String username, int page, int size) {
        Customer customer = currentCustomer(username);
        Pageable pageable = PageRequest.of(Math.max(page, 0), size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        Page<Order> result = orderRepository.findByCustomerId(customer.getId(), pageable);

        Map<Long, PaymentStatus> paymentStatuses = new HashMap<>();
        List<Long> ids = result.getContent().stream().map(Order::getId).toList();
        if (!ids.isEmpty()) {
            for (Object[] row : paymentRepository.findStatusesByOrderIds(ids)) {
                paymentStatuses.putIfAbsent((Long) row[0], (PaymentStatus) row[1]);
            }
        }
        return result.map(o -> new MyOrderListItem(
                o.getOrderNumber(), o.getCreatedAt(),
                o.getItems().stream().mapToInt(OrderItem::getQuantity).sum(),
                o.getTotalAmount(), o.getStatus(),
                paymentStatuses.getOrDefault(o.getId(), PaymentStatus.UNPAID),
                o.getStatus() == OrderStatus.SHIPPED,
                feedbackRepository.existsByOrderId(o.getId())));
    }

    @Transactional(readOnly = true)
    public MyOrderDetail myOrder(String username, String orderNumber) {
        Customer customer = currentCustomer(username);
        Order o = orderRepository.findByOrderNumberAndCustomerId(orderNumber, customer.getId())
                .orElseThrow(() -> new BusinessException("Order not found"));
        Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(o.getId()).orElse(null);
        PaymentStatus paymentStatus = payment == null ? PaymentStatus.UNPAID : payment.getStatus();

        List<OrderItemView> items = o.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getId))
                .map(i -> new OrderItemView(i.getProduct().getId(), i.getProductName(),
                        i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                .toList();

        return new MyOrderDetail(
                o.getOrderNumber(), o.getStatus(), step(o.getStatus()), o.getCreatedAt(),
                o.getShippingAddress(), o.getContactPhone(), o.getNote(),
                methodLabel(o.getPaymentMethod()), paymentStatus,
                payment == null ? null : payment.getPaidAt(),
                o.getSubtotal(), o.getShippingFee(), o.getTotalAmount(), items,
                o.getStatus() == OrderStatus.PENDING,
                paymentStatus == PaymentStatus.UNPAID
                        && o.getPaymentMethod() != PaymentMethod.CASH_ON_DELIVERY
                        && o.getStatus() != OrderStatus.CANCELLED,
                o.getStatus() == OrderStatus.SHIPPED,
                feedbackRepository.findByOrderId(o.getId())
                        .map(f -> new DeliveryFeedbackView(f.getStars(), f.getComment(), f.getCreatedAt()))
                        .orElse(null));
    }

    @Transactional
    public void cancel(String username, String orderNumber) {
        Customer customer = currentCustomer(username);
        Long orderId = orderRepository.findIdByOrderNumberAndCustomerId(orderNumber, customer.getId())
                .orElseThrow(() -> new BusinessException("Order not found"));
        orderService.cancelPendingOrder(orderId, username);
    }

    @Transactional
    public void markReceived(String username, String orderNumber) {
        Customer customer = currentCustomer(username);
        Long orderId = orderRepository.findIdByOrderNumberAndCustomerId(orderNumber, customer.getId())
                .orElseThrow(() -> new BusinessException("Order not found"));
        orderService.updateStatus(orderId, OrderStatus.DELIVERED, username);
    }

    // ----------------------S------------------------------------------ helpers

    private Customer currentCustomer(String username) {
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        return user.getCustomer();
    }
}