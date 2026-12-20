package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SaleItemRow(LocalDateTime createdAt, Long productId, String productName,
                          Integer quantity, BigDecimal lineTotal, BigDecimal unitCost) {
}