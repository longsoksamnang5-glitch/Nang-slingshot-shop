package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MyOrderListItem(String orderNumber, LocalDateTime createdAt, int itemCount,
                              BigDecimal totalAmount, OrderStatus status, PaymentStatus paymentStatus,
                              boolean canMarkReceived, boolean hasFeedback) {
}