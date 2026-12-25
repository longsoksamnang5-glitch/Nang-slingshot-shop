package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record MyOrderDetail(
        String orderNumber,
        OrderStatus status,
        int step,                       // 0-4 along the workflow, -1 when cancelled
        LocalDateTime createdAt,
        String shippingAddress,
        String contactPhone,
        String note,
        String paymentMethodLabel,
        PaymentStatus paymentStatus,
        LocalDateTime paidAt,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal totalAmount,
        List<OrderItemView> items,
        boolean canCancel,
        boolean awaitingPayment,
        boolean canMarkReceived,
        DeliveryFeedbackView feedback) {
}