package com.example.demo.dto;

import java.math.BigDecimal;

public record ApiOrderItemResponse(String productName, BigDecimal unitPrice,
                                   int quantity, BigDecimal lineTotal) {
}
