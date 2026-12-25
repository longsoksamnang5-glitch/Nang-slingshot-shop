package com.example.demo.dto;

import java.time.LocalDateTime;

public record FeedbackListItem(
        Long id,
        Long orderId,
        String orderNumber,
        String customerName,
        int stars,
        String comment,
        boolean unread,
        LocalDateTime createdAt) {
}
