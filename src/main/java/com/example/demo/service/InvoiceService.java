package com.example.demo.service;

import com.example.demo.dto.InvoiceView;
import com.example.demo.dto.OrderItemView;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Payment;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class InvoiceService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ApplicationUserRepository userRepository;

    public InvoiceService(OrderRepository orderRepository,
                          PaymentRepository paymentRepository,
                          ApplicationUserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
    }

    /** Admin and Staff: any order, including a cancelled one (it is printed with a Cancelled stamp). */
    @Transactional(readOnly = true)
    public InvoiceView forStaff(Long orderId) {
        Order order = orderRepository.findDetailById(orderId)
                .orElseThrow(() -> new BusinessException("Order not found"));
        return build(order);
    }

    /** A customer: only their own orders, and not a cancelled one. */
    @Transactional(readOnly = true)
    public InvoiceView forCustomer(String username, String orderNumber) {
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        Order order = orderRepository.findByOrderNumberAndCustomerId(orderNumber, user.getCustomer().getId())
                .orElseThrow(() -> new BusinessException("Order not found"));
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BusinessException("This order was cancelled, so there is no invoice.");
        }
        return build(order);
    }

    // ---------------------------------------------------------------- helpers

    private InvoiceView build(Order o) {
        Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(o.getId()).orElse(null);
        PaymentStatus paymentStatus = payment == null ? PaymentStatus.UNPAID : payment.getStatus();

        List<OrderItemView> items = o.getItems().stream()
                .sorted(Comparator.comparing(OrderItem::getId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(i -> new OrderItemView(i.getProduct().getId(), i.getProductName(),
                        i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                .toList();
        int units = items.stream().mapToInt(OrderItemView::quantity).sum();

        Customer c = o.getCustomer();
        return new InvoiceView(
                o.getOrderNumber(), o.getCreatedAt(),
                OrderService.label(o.getStatus()), o.getStatus() == OrderStatus.CANCELLED,
                c.getFullName(), c.getPhone(), c.getEmail(),
                o.getShippingAddress(), o.getContactPhone(), o.getNote(),
                CustomerOrderService.methodLabel(o.getPaymentMethod()),
                capitalize(paymentStatus.name()),
                payment == null ? null : payment.getPaidAt(),
                o.getSubtotal(), o.getShippingFee(), o.getTotalAmount(),
                units, items);
    }

    private static String capitalize(String name) {
        return name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT);
    }
}