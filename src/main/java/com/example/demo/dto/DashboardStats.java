package com.example.demo.dto;

import java.math.BigDecimal;

public record DashboardStats(
        long totalProducts,
        long totalOrders,
        long totalCustomers,
        BigDecimal totalRevenue,
        BigDecimal collected,
        BigDecimal unpaid,
        BigDecimal costOfGoods,
        BigDecimal totalExpenses,
        BigDecimal netProfit,
        long lowStockProducts,
        long outOfStockProducts) {
}