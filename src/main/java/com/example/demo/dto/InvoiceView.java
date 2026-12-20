package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Everything printed on an invoice or a packing slip. */
public record InvoiceView(
        String orderNumber,
        LocalDateTime issuedAt,
        String statusLabel,
        boolean cancelled,
        String customerName,
        String customerPhone,
        String customerEmail,
        String shippingAddress,
        String contactPhone,
        String note,
        String paymentMethodLabel,
        String paymentStatusLabel,
        LocalDateTime paidAt,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal totalAmount,
        int totalUnits,
        List<OrderItemView> items) {
}