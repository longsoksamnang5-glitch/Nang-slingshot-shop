package com.example.demo.dto;

import java.math.BigDecimal;

public record InventorySummary(
        long totalProducts,
        long totalUnits,
        BigDecimal inventoryValue,
        long lowStockCount,
        long outOfStockCount) {
}