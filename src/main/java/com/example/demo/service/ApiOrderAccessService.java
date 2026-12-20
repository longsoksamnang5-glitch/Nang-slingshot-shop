package com.example.demo.service;

import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Order;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.Role;
import org.springframework.stereotype.Service;

@Service
public class ApiOrderAccessService {

    public boolean canRead(Customer customer, Order order) {
        return customer != null
                && order != null
                && order.getCustomer() != null
                && order.getCustomer().getId().equals(customer.getId());
    }

    public boolean canChangeStatus(Role role, OrderStatus target) {
        if (role == Role.ADMIN || role == Role.STAFF) {
            return true;
        }
        return role == Role.CUSTOMER && target == OrderStatus.CANCELLED;
    }
}
