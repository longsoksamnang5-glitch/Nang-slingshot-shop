package com.example.demo.dto;

import java.math.BigDecimal;

public record DeliveryAddressView(
        Long id,
        String address,
        String note,
        BigDecimal latitude,
        BigDecimal longitude) {
}
