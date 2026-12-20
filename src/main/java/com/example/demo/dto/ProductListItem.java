package com.example.demo.dto;

import com.example.demo.enums.ProductStatus;

import java.math.BigDecimal;

public record ProductListItem(
        Long id,
        String name,
        String sku,
        String categoryName,
        BigDecimal sellingPrice,
        BigDecimal costPrice,
        int stockQuantity,
        int minStockAlert,
        ProductStatus status,
        String imageUrl,
        boolean lowStock,
        boolean outOfStock) {
}