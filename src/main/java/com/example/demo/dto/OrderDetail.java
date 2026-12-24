package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderDetail(
        Long id,
        String orderNumber,
        OrderStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        String customerName,
        String customerPhone,
        String customerEmail,
        String shippingAddress,
        String contactPhone,
        String note,
        BigDecimal shippingLatitude,
        BigDecimal shippingLongitude,
        PaymentMethod paymentMethod,
        PaymentStatus paymentStatus,
        LocalDateTime paidAt,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal totalAmount,
        boolean stockDeducted,
        boolean canMarkPaid,
        List<OrderItemView> items,
        List<OrderAction> actions) {
}