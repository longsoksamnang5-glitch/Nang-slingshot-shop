package com.example.demo.dto;

import java.math.BigDecimal;

public record PaymentTotals(BigDecimal paid, BigDecimal unpaid, BigDecimal refunded) {
}
