package com.example.demo.dto;

import java.time.LocalDateTime;

public record DeliveryFeedbackView(
        int stars,
        String comment,
        LocalDateTime createdAt) {
}
