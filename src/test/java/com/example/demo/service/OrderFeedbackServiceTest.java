package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.OrderFeedbackRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.dto.FeedbackForm;
import com.example.demo.enums.OrderStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ConflictException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderFeedbackServiceTest {

    @Mock
    private ApplicationUserRepository userRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderFeedbackRepository feedbackRepository;

    private OrderFeedbackService service;

    @BeforeEach
    void setUp() {
        service = new OrderFeedbackService(userRepository, orderRepository, feedbackRepository);
    }

    @Test
    void deliveredOwnOrderAcceptsValidFeedback() {
        Customer customer = customer(10L);
        ApplicationUser user = user("buyer", customer);
        Order order = order(20L, "ORD-20", customer, OrderStatus.DELIVERED);
        when(userRepository.findWithCustomerByUsername("buyer")).thenReturn(Optional.of(user));
        when(orderRepository.findByOrderNumberAndCustomerId("ORD-20", 10L)).thenReturn(Optional.of(order));
        when(feedbackRepository.existsByOrderId(20L)).thenReturn(false);

        FeedbackForm form = form(5, "Fast delivery");
        service.submit("buyer", "ORD-20", form);

        verify(feedbackRepository).saveAndFlush(argThat(feedback ->
                feedback.getStars() == 5
                        && "Fast delivery".equals(feedback.getComment())
                        && feedback.getOrder() == order
                        && feedback.getCustomer() == customer));
    }

    @Test
    void duplicateFeedbackIsRejected() {
        Customer customer = customer(10L);
        Order order = order(20L, "ORD-20", customer, OrderStatus.DELIVERED);
        when(userRepository.findWithCustomerByUsername("buyer"))
                .thenReturn(Optional.of(user("buyer", customer)));
        when(orderRepository.findByOrderNumberAndCustomerId("ORD-20", 10L)).thenReturn(Optional.of(order));
        when(feedbackRepository.existsByOrderId(20L)).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.submit("buyer", "ORD-20", form(4, null)));

        assertEquals("You have already submitted feedback for this order", exception.getMessage());
        verify(feedbackRepository, never()).saveAndFlush(any());
    }

    @Test
    void anotherUsersOrderIsNotVisibleOrRateable() {
        Customer caller = customer(11L);
        when(userRepository.findWithCustomerByUsername("other"))
                .thenReturn(Optional.of(user("other", caller)));
        when(orderRepository.findByOrderNumberAndCustomerId("ORD-20", 11L)).thenReturn(Optional.empty());

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.submit("other", "ORD-20", form(5, null)));

        assertEquals("Order not found", exception.getMessage());
        verify(feedbackRepository, never()).existsByOrderId(any());
    }

    @Test
    void notDeliveredOrderIsRejected() {
        Customer customer = customer(10L);
        Order order = order(20L, "ORD-20", customer, OrderStatus.SHIPPED);
        when(userRepository.findWithCustomerByUsername("buyer"))
                .thenReturn(Optional.of(user("buyer", customer)));
        when(orderRepository.findByOrderNumberAndCustomerId("ORD-20", 10L)).thenReturn(Optional.of(order));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> service.submit("buyer", "ORD-20", form(5, null)));

        assertEquals("You can rate the delivery only after the order is delivered", exception.getMessage());
        verify(feedbackRepository, never()).saveAndFlush(any());
    }

    @Test
    void invalidStarsAndLongCommentAreRejected() {
        FeedbackForm zero = form(0, null);
        FeedbackForm tooMany = form(6, null);
        FeedbackForm longComment = form(5, "x".repeat(501));

        Customer customer = customer(10L);
        Order order = order(20L, "ORD-20", customer, OrderStatus.DELIVERED);
        when(userRepository.findWithCustomerByUsername("buyer"))
                .thenReturn(Optional.of(user("buyer", customer)));
        when(orderRepository.findByOrderNumberAndCustomerId(anyString(), eq(10L)))
                .thenReturn(Optional.of(order));

        assertThrows(BusinessException.class, () -> service.submit("buyer", "ORD-20", zero));
        assertThrows(BusinessException.class, () -> service.submit("buyer", "ORD-20", tooMany));
        assertThrows(BusinessException.class, () -> service.submit("buyer", "ORD-20", longComment));
        verify(feedbackRepository, never()).saveAndFlush(any());
    }

    private static Customer customer(Long id) {
        Customer customer = new Customer();
        customer.setId(id);
        customer.setFullName("Buyer");
        customer.setPhone("012345");
        return customer;
    }

    private static ApplicationUser user(String username, Customer customer) {
        ApplicationUser user = new ApplicationUser();
        user.setUsername(username);
        user.setCustomer(customer);
        return user;
    }

    private static Order order(Long id, String number, Customer customer, OrderStatus status) {
        Order order = new Order();
        order.setId(id);
        order.setOrderNumber(number);
        order.setCustomer(customer);
        order.setStatus(status);
        return order;
    }

    private static FeedbackForm form(Integer stars, String comment) {
        FeedbackForm form = new FeedbackForm();
        form.setStars(stars);
        form.setComment(comment);
        return form;
    }
}
