package com.example.demo.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ExpenseRow(LocalDate date, String category, BigDecimal amount) {
}