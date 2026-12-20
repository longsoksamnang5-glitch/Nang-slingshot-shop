package com.example.demo.dto;

import java.math.BigDecimal;

public record ApiProductResponse(
        Long id,
        String name,
        String description,
        BigDecimal price,
        int quantity,
        String image,
        Long categoryId,
        String categoryName,
        boolean status
) {
}
