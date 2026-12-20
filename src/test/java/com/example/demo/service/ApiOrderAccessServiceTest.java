package com.example.demo.service;

import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApiOrderAccessServiceTest {

    private final ApiOrderAccessService access = new ApiOrderAccessService();

    @Test
    void customerCanReadTheirOwnOrder() {
        Customer customer = new Customer();
        customer.setId(10L);
        Order order = new Order();
        order.setCustomer(customer);

        assertTrue(access.canRead(customer, order));
    }

    @Test
    void customerCannotReadAnotherCustomersOrder() {
        Customer owner = new Customer();
        owner.setId(10L);
        Customer caller = new Customer();
        caller.setId(11L);
        Order order = new Order();
        order.setCustomer(owner);

        assertFalse(access.canRead(caller, order));
    }

    @Test
    void customerCanOnlyRequestCancellation() {
        assertTrue(access.canChangeStatus(Role.CUSTOMER, OrderStatus.CANCELLED));
        assertFalse(access.canChangeStatus(Role.CUSTOMER, OrderStatus.CONFIRMED));
        assertFalse(access.canChangeStatus(Role.CUSTOMER, OrderStatus.PROCESSING));
    }

    @Test
    void staffAndAdminCanChangeWorkflowStatus() {
        assertTrue(access.canChangeStatus(Role.ADMIN, OrderStatus.CONFIRMED));
        assertTrue(access.canChangeStatus(Role.STAFF, OrderStatus.DELIVERED));
    }
}
