package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ApiOrderSummary(Long id, String orderNumber, String customer,
                              int itemCount, BigDecimal total,
                              OrderStatus status, LocalDateTime createdAt) {
}
