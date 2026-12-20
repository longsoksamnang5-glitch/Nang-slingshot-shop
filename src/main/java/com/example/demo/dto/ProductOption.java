package com.example.demo.dto;

import java.math.BigDecimal;

public record ProductOption(Long id, String name, String sku, int stock, BigDecimal costPrice) {
}