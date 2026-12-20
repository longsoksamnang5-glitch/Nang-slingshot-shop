package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record CustomerDetail(
        Long id,
        String fullName,
        String phone,
        String email,
        String address,
        LocalDateTime createdAt,
        long orderCount,
        BigDecimal totalSpent,
        LocalDateTime lastOrderAt,
        String accountUsername,      // null when the customer has no online account
        boolean accountEnabled,
        List<CustomerOrderRow> orders,
        boolean moreOrders) {
}