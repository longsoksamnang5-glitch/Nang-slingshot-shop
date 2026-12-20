package com.example.demo.dto;

import com.example.demo.enums.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AuctionCheckoutRequest(
        @NotBlank(message = "Shipping address is required")
        @Size(max = 500, message = "Shipping address must be at most 500 characters")
        String shippingAddress,
        @NotBlank(message = "Phone number is required")
        @Size(max = 30, message = "Phone number must be at most 30 characters")
        String contactPhone,
        @NotNull(message = "Choose a payment method")
        PaymentMethod paymentMethod,
        @Size(max = 500, message = "Note must be at most 500 characters")
        String note
) {}
