package com.example.demo.dto;

import java.math.BigDecimal;
import java.util.List;

public record ApiCartResponse(List<ApiCartLine> lines, int itemCount, BigDecimal subtotal,
                              BigDecimal shippingFee, BigDecimal total,
                              BigDecimal freeShippingRemaining, List<String> notices) {
}
