package com.example.demo.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartView(List<CartLine> lines, int itemCount, BigDecimal subtotal, BigDecimal shippingFee,
                       BigDecimal total, BigDecimal freeShippingRemaining, List<String> notices) {

    public boolean isEmpty() {
        return lines.isEmpty();
    }
}