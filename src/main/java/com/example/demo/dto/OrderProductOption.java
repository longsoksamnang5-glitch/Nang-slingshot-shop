package com.example.demo.dto;

import java.math.BigDecimal;

public record OrderProductOption(Long id, String name, String sku, int stock, BigDecimal price) {
}