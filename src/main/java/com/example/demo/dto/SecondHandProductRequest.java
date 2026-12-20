package com.example.demo.dto;

import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;
import com.example.demo.enums.SaleMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record SecondHandProductRequest(
        @NotNull(message = "Product details are required")
        @Valid Product product,
        @NotNull(message = "Condition grade is required")
        ConditionGrade conditionGrade,
        @Size(max = 1000, message = "Condition notes must be at most 1000 characters")
        String conditionNotes,
        @Size(max = 500, message = "Known defects must be at most 500 characters")
        String knownDefects,
        @Size(max = 300, message = "Included items must be at most 300 characters")
        String includedItems,
        @Min(value = 1990, message = "Year bought must be 1990 or later")
        Integer yearBought,
        @DecimalMin(value = "0.00", message = "Original price cannot be negative")
        @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
        BigDecimal originalPrice,
        @NotNull(message = "Sale mode is required")
        SaleMode saleMode
) {
    public record Product(
            @NotBlank(message = "Product name is required")
            @Size(max = 150, message = "Name must be at most 150 characters")
            String name,
            @NotBlank(message = "SKU is required")
            @Size(max = 50, message = "SKU must be at most 50 characters")
            @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "SKU may only contain letters, numbers, dot, dash and underscore")
            String sku,
            @NotNull(message = "Please choose a category")
            Long categoryId,
            @Size(max = 2000, message = "Description must be at most 2000 characters")
            String description,
            @NotNull(message = "Selling price is required")
            @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
            @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
            BigDecimal sellingPrice,
            @NotNull(message = "Cost price is required")
            @DecimalMin(value = "0.00", message = "Cost price cannot be negative")
            @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
            BigDecimal costPrice,
            @NotNull(message = "Minimum stock alert is required")
            @Min(value = 0, message = "Minimum stock cannot be negative")
            Integer minStockAlert,
            @NotNull(message = "Product status is required")
            ProductStatus status
    ) {}
}
