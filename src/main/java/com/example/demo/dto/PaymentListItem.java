package com.example.demo.dto;

import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentListItem(Long paymentId, Long orderId, String orderNumber,
                              String customerName, PaymentMethod method,
                              BigDecimal amount, PaymentStatus status, LocalDateTime paidAt) {
}
