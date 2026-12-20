package com.example.demo.dto;

import java.math.BigDecimal;

public record ShopSettings(String name, String facebookUrl, String telegramUrl, String phone, String email,
                           String address, String paymentInstructions,
                           BigDecimal shippingFee, BigDecimal freeShippingOver) {

    public ShopInfo toInfo() {
        return new ShopInfo(name, facebookUrl, telegramUrl, phone, email, address, paymentInstructions);
    }
}