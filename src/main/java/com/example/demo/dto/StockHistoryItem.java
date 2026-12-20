package com.example.demo.dto;

import com.example.demo.enums.StockMovementType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record StockHistoryItem(
        Long id,
        LocalDate movementDate,
        LocalDateTime recordedAt,
        String productName,
        String sku,
        StockMovementType type,
        int quantity,
        int previousQuantity,
        int newQuantity,
        BigDecimal unitCost,
        String supplierName,
        String orderNumber,
        String reason,
        String performedBy) {
}