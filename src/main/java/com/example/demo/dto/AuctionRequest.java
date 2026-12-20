package com.example.demo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AuctionRequest(
        @NotNull(message = "Please choose a product")
        Long productId,
        @NotNull(message = "Starting price is required")
        @DecimalMin(value = "0.01", message = "Starting price must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
        BigDecimal startingPrice,
        @DecimalMin(value = "0.00", message = "Reserve price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
        BigDecimal reservePrice,
        @NotNull(message = "Minimum increment is required")
        @DecimalMin(value = "0.01", message = "Minimum increment must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
        BigDecimal minIncrement,
        @DecimalMin(value = "0.01", message = "Buy-now price must be greater than zero")
        @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
        BigDecimal buyNowPrice,
        @NotNull(message = "Start time is required")
        LocalDateTime startTime,
        @NotNull(message = "End time is required")
        LocalDateTime endTime
) {}
