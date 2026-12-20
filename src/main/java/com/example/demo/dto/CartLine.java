package com.example.demo.dto;

import java.math.BigDecimal;

public record CartLine(Long productId, String name, String sku, String imageUrl,
                       BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
}