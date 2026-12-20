package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CustomerOrderRow(Long id, String orderNumber, LocalDateTime createdAt,
                               BigDecimal totalAmount, OrderStatus status) {
}