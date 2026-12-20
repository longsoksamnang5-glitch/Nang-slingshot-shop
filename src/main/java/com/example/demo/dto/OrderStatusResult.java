package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;

public record OrderStatusResult(String orderNumber, OrderStatus from, OrderStatus to,
                                boolean stockDeducted, boolean stockRestored, boolean refundRequired) {
}