package com.example.demo.dto;

import java.math.BigDecimal;

public record ShopProductView(
        Long id,
        String name,
        String sku,
        Long categoryId,
        String categoryName,
        String description,
        BigDecimal price,
        int stock,
        String imageUrl,
        boolean lowStock,
        boolean inStock,
        long popularUnits,
        long allTimeUnits,
        boolean pinned) {

    public ShopProductView(Long id, String name, String sku, Long categoryId, String categoryName,
                           String description, BigDecimal price, int stock, String imageUrl,
                           boolean lowStock, boolean inStock) {
        this(id, name, sku, categoryId, categoryName, description, price, stock, imageUrl,
                lowStock, inStock, 0, 0, false);
    }
}
