package com.example.demo.api;

import com.example.demo.dto.*;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.Payment;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ConflictException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.service.CartService;
import com.example.demo.service.OrderService;
import com.example.demo.service.SettingsService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class ApiOrderController {

    private final OrderService orderService;
    private final ApplicationUserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final CartService cartService;
    private final SettingsService settingsService;

    public ApiOrderController(OrderService orderService,
                              ApplicationUserRepository userRepository,
                              CustomerRepository customerRepository,
                              OrderRepository orderRepository,
                              PaymentRepository paymentRepository,
                              CartService cartService,
                              SettingsService settingsService) {
        this.orderService = orderService;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.cartService = cartService;
        this.settingsService = settingsService;
    }

    @GetMapping
    public Page<ApiOrderSummary> list(@RequestParam(required = false) OrderStatus status,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      Authentication authentication) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(page, 0), safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));

        if (isStaff(authentication)) {
            return orderRepository.search("", status != null, status == null
                            ? OrderStatus.PENDING : status, pageable)
                    .map(this::toSummary);
        }
        Customer customer = customerFor(authentication.getName());
        if (status == null) {
            return orderRepository.findByCustomerId(customer.getId(), pageable).map(this::toSummary);
        }
        return orderRepository.findByCustomerIdAndStatus(customer.getId(), status, pageable)
                .map(this::toSummary);
    }

    @GetMapping("/{id}")
    public ApiOrderDetailResponse get(@PathVariable Long id, Authentication authentication) {
        Order order = orderRepository.findDetailById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        if (!isStaff(authentication)
                && !order.getCustomer().getId().equals(customerFor(authentication.getName()).getId())) {
            throw new ResourceNotFoundException("Order not found");
        }
        return toDetail(order);
    }

    @PostMapping
    public ResponseEntity<ApiOrderDetailResponse> create(
            @Valid @RequestBody ApiOrderRequest request,
            HttpSession session,
            Authentication authentication) {
        Customer customer;
        List<OrderLine> lines;

        if (isStaff(authentication)) {
            if (request.getCustomerId() == null) {
                throw new BusinessException("customerId is required for staff-created orders");
            }
            customer = customerRepository.findById(request.getCustomerId())
                    .orElseThrow(() -> new BusinessException("Customer not found"));
            lines = requestLines(request);
        } else {
            customer = customerFor(authentication.getName());
            if (request.getItems() == null) {
                CartView cart = cartService.view(session, principal(authentication.getName()));
                if (cart.isEmpty()) {
                    throw new BusinessException("Your cart is empty");
                }
                if (!cart.notices().isEmpty()) {
                    throw new BusinessException("Your cart was updated. Review it before checkout.");
                }
                lines = cartService.toOrderLines(cart);
            } else {
                lines = requestLines(request);
            }
        }

        if (lines.isEmpty()) {
            throw new BusinessException("Add at least one product to the order");
        }
        Order order = orderService.createOrder(customer, lines,
                settingsService.get().shippingFee(), request.getPaymentMethod(),
                request.getShippingAddress(), request.getContactPhone(), request.getNote(),
                request.getLatitude(), request.getLongitude(), authentication.getName());

        if (!isStaff(authentication) && request.getItems() == null) {
            cartService.clear(session, principal(authentication.getName()));
        }
        Order saved = orderRepository.findDetailById(order.getId())
                .orElse(order);
        return ResponseEntity.created(URI.create("/api/orders/" + saved.getId()))
                .body(toDetail(saved));
    }

    @PutMapping("/{id}/status")
    public ApiOrderDetailResponse status(@PathVariable Long id,
                                         @Valid @RequestBody ApiOrderStatusRequest request,
                                         Authentication authentication) {
        try {
            if (isStaff(authentication)) {
                orderService.updateStatus(id, request.getStatus(), authentication.getName());
            } else {
                Order order = orderRepository.findDetailById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
                if (!order.getCustomer().getId().equals(customerFor(authentication.getName()).getId())) {
                    throw new ResourceNotFoundException("Order not found");
                }
                if (request.getStatus() != OrderStatus.CANCELLED) {
                    throw new ConflictException("Customers can only cancel their own Pending order");
                }
                orderService.cancelPendingOrder(id, authentication.getName());
            }
        } catch (BusinessException ex) {
            if (ex instanceof ConflictException || ex instanceof ResourceNotFoundException) {
                throw ex;
            }
            throw new ConflictException(ex.getMessage());
        }
        Order saved = orderRepository.findDetailById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        return toDetail(saved);
    }

    private List<OrderLine> requestLines(ApiOrderRequest request) {
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw new BusinessException("Add at least one product to the order");
        }
        return request.getItems().stream()
                .map(item -> new OrderLine(item.getProductId(), item.getQuantity()))
                .toList();
    }

    private Customer customerFor(String username) {
        ApplicationUser user = userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        return user.getCustomer();
    }

    private static boolean isStaff(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_STAFF"));
    }

    private static java.security.Principal principal(String name) {
        return () -> name;
    }

    private ApiOrderSummary toSummary(Order order) {
        return new ApiOrderSummary(order.getId(), order.getOrderNumber(),
                order.getCustomer().getFullName(),
                order.getItems().stream().mapToInt(item -> item.getQuantity()).sum(),
                order.getTotalAmount(), order.getStatus(), order.getCreatedAt());
    }

    private ApiOrderDetailResponse toDetail(Order order) {
        Payment payment = paymentRepository.findFirstByOrderIdOrderByIdAsc(order.getId()).orElse(null);
        PaymentStatus paymentStatus = payment == null ? PaymentStatus.UNPAID : payment.getStatus();
        List<ApiOrderItemResponse> items = order.getItems().stream()
                .sorted(java.util.Comparator.comparing(item -> item.getId()))
                .map(item -> new ApiOrderItemResponse(item.getProductName(),
                        item.getUnitPrice(), item.getQuantity(), item.getLineTotal()))
                .toList();
        return new ApiOrderDetailResponse(order.getId(), order.getOrderNumber(),
                order.getCustomer().getFullName(), items, order.getSubtotal(),
                order.getShippingFee(), order.getTotalAmount(), order.getStatus(),
                new ApiOrderPaymentResponse(order.getPaymentMethod(), paymentStatus),
                order.getCreatedAt());
    }
}
