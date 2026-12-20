package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.dto.InvoiceView;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ApplicationUserRepository userRepository;

    @InjectMocks
    private InvoiceService invoiceService;

    @Test
    void customerCanPrintTheirOwnOrderInvoice() {
        Customer customer = customer(42L);
        ApplicationUser user = customerUser(customer);
        Order order = order(17L, "ORD-17", customer);
        when(userRepository.findWithCustomerByUsername("buyer")).thenReturn(Optional.of(user));
        when(orderRepository.findByOrderNumberAndCustomerId("ORD-17", 42L)).thenReturn(Optional.of(order));
        when(paymentRepository.findFirstByOrderIdOrderByIdAsc(17L)).thenReturn(Optional.empty());

        InvoiceView invoice = invoiceService.forCustomer("buyer", "ORD-17");

        assertEquals("ORD-17", invoice.orderNumber());
        assertEquals("Customer 42", invoice.customerName());
        verify(orderRepository).findByOrderNumberAndCustomerId("ORD-17", 42L);
    }

    @Test
    void customerCannotPrintAnotherCustomersInvoice() {
        Customer customer = customer(42L);
        when(userRepository.findWithCustomerByUsername("buyer"))
                .thenReturn(Optional.of(customerUser(customer)));
        when(orderRepository.findByOrderNumberAndCustomerId("ORD-99", 42L))
                .thenReturn(Optional.empty());

        assertThrows(BusinessException.class, () -> invoiceService.forCustomer("buyer", "ORD-99"));

        verify(orderRepository).findByOrderNumberAndCustomerId("ORD-99", 42L);
        verifyNoInteractions(paymentRepository);
    }

    private static Customer customer(Long id) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setFullName("Customer " + id);
        customer.setPhone("012345678");
        return customer;
    }

    private static ApplicationUser customerUser(Customer customer) {
        ApplicationUser user = new ApplicationUser();
        user.setUsername("buyer");
        user.setCustomer(customer);
        return user;
    }

    private static Order order(Long id, String orderNumber, Customer customer) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNumber(orderNumber);
        order.setCustomer(customer);
        order.setStatus(OrderStatus.CONFIRMED);
        order.setPaymentMethod(PaymentMethod.CASH_ON_DELIVERY);
        return order;
    }
}