package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SaleRow(LocalDateTime createdAt, BigDecimal total) {
}