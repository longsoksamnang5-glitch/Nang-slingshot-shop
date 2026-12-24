package com.example.demo.dto;

import java.math.BigDecimal;

public record ReverseGeocodeResponse(
        String address,
        BigDecimal latitude,
        BigDecimal longitude) {
}
