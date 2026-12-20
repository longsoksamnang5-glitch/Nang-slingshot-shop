package com.example.demo.service;

import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.Payment;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.OrderForm;
import com.example.demo.dto.OrderLine;
import com.example.demo.dto.OrderLineForm;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private StockService stockService;
    @Mock
    private AuditService auditService;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, paymentRepository, productRepository,
                customerRepository, stockService, auditService);
    }

    @Test
    void createsPendingOrderAndDeductsStockInTheCreationFlow() {
        Customer customer = existingCustomer();
        Product product = activeProduct();
        when(stockService.lockAndValidateNewOrder(Map.of(1L, 2)))
                .thenReturn(Map.of(1L, product));
        when(orderRepository.existsByOrderNumber(any())).thenReturn(false);

        Order order = orderService.createOrder(customer, List.of(new OrderLine(1L, 2)),
                BigDecimal.ZERO, PaymentMethod.CASH_ON_DELIVERY,
                null, null, null, "customer");

        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(2, order.getItems().get(0).getQuantity());
        assertEquals(0, new BigDecimal("20.00").compareTo(order.getTotalAmount()));
        verify(stockService).lockAndValidateNewOrder(Map.of(1L, 2));
        verify(stockService).deductForOrder(order, "customer");
        verify(paymentRepository).save(any(Payment.class));
    }

    @Test
    void shortageForNewAdminCustomerPersistsNothing() {
        when(stockService.lockAndValidateNewOrder(Map.of(1L, 2)))
                .thenThrow(new BusinessException("Not enough stock"));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> orderService.createAdminOrder(newCustomerForm(), "staff"));

        assertEquals("Not enough stock", exception.getMessage());
        verify(customerRepository, never()).save(any(Customer.class));
        verify(orderRepository, never()).save(any(Order.class));
        verify(paymentRepository, never()).save(any(Payment.class));
        verify(stockService, never()).deductForOrder(any(Order.class), any());
        verifyNoInteractions(auditService);
    }

    @Test
    void confirmingNewlyCreatedOrderDoesNotDeductStockAgain() {
        Order order = order(OrderStatus.PENDING, true);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));

        orderService.updateStatus(1L, OrderStatus.CONFIRMED, "staff");

        assertTrue(order.isStockDeducted());
        verify(stockService, never()).deductForOrder(any(Order.class), any());
    }

    @Test
    void oldPendingOrderWithoutStockFlagDeductsAtItsFirstAdvance() {
        Order order = order(OrderStatus.PENDING, false);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        org.mockito.Mockito.doAnswer(invocation -> {
            order.setStockDeducted(true);
            return null;
        }).when(stockService).deductForOrder(order, "staff");

        orderService.updateStatus(1L, OrderStatus.CONFIRMED, "staff");

        assertTrue(order.isStockDeducted());
        verify(stockService).deductForOrder(order, "staff");
    }

    @Test
    void cancellingOldPendingOrderDoesNotAttemptDeductionOrMarkStockRestored() {
        Order order = order(OrderStatus.PENDING, false);
        when(orderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(order));
        when(paymentRepository.findFirstByOrderIdOrderByIdAsc(1L)).thenReturn(Optional.empty());

        orderService.updateStatus(1L, OrderStatus.CANCELLED, "staff");

        assertFalse(order.isStockDeducted());
        verify(stockService).restoreForOrder(order, "staff");
        verify(stockService, never()).deductForOrder(any(Order.class), any());
    }

    private static Customer existingCustomer() {
        Customer customer = new Customer();
        customer.setId(5L);
        customer.setFullName("Test Customer");
        customer.setPhone("123456");
        return customer;
    }

    private static Product activeProduct() {
        Product product = new Product();
        product.setId(1L);
        product.setName("Test Product");
        product.setSku("TEST-1");
        product.setSellingPrice(new BigDecimal("10.00"));
        product.setCostPrice(new BigDecimal("4.00"));
        product.setStockQuantity(5);
        product.setStatus(ProductStatus.ACTIVE);
        return product;
    }

    private static OrderForm newCustomerForm() {
        OrderForm form = new OrderForm();
        form.setNewCustomerName("New Customer");
        form.setNewCustomerPhone("555123");
        form.setLines(List.of(line(1L, 2)));
        form.setShippingFee(BigDecimal.ZERO);
        return form;
    }

    private static OrderLineForm line(Long productId, int quantity) {
        OrderLineForm line = new OrderLineForm();
        line.setProductId(productId);
        line.setQuantity(quantity);
        return line;
    }

    private static Order order(OrderStatus status, boolean stockDeducted) {
        Order order = new Order();
        order.setId(1L);
        order.setOrderNumber("ORD-TEST");
        order.setCustomer(existingCustomer());
        order.setStatus(status);
        order.setStockDeducted(stockDeducted);
        return order;
    }
}
