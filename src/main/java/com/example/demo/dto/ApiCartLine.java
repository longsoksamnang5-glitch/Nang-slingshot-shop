package com.example.demo.dto;

import java.math.BigDecimal;

public record ApiCartLine(Long productId, String name, String sku, String image,
                          BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
}
