package com.example.demo.dto;

import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;

import java.math.BigDecimal;
import java.util.List;

public final class SecondHandProductDtos {

    private SecondHandProductDtos() {}

    public record SecondHandProduct(
            Long productId,
            String name,
            String sku,
            Long categoryId,
            String categoryName,
            String description,
            BigDecimal sellingPrice,
            int stockQuantity,
            ProductStatus status,
            String imageUrl,
            List<String> imageUrls,
            ConditionGrade conditionGrade,
            String conditionNotes,
            String knownDefects,
            String includedItems,
            Integer yearBought,
            BigDecimal originalPrice
    ) {
        public Integer savingsPercent() {
            if (originalPrice == null || originalPrice.signum() <= 0
                    || originalPrice.compareTo(sellingPrice) <= 0) {
                return null;
            }
            return originalPrice.subtract(sellingPrice)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(originalPrice, 0, java.math.RoundingMode.HALF_UP)
                    .intValue();
        }
    }

    public record SecondHandProductAdmin(
            SecondHandProduct product,
            BigDecimal costPrice,
            int minStockAlert
    ) {}
}
