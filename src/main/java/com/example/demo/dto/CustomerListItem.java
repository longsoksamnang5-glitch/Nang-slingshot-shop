package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerListItem(Long id, String fullName, String phone, String email,
                               LocalDateTime createdAt, long orderCount,
                               BigDecimal totalSpent, LocalDateTime lastOrderAt) {
}