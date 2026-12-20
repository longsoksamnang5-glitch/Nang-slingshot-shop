package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record ApiOrderDetailResponse(
        Long id,
        String orderNumber,
        String customer,
        List<ApiOrderItemResponse> items,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal total,
        OrderStatus status,
        ApiOrderPaymentResponse payment,
        LocalDateTime createdAt
) {
}
