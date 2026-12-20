package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record DailyReportData(
        LocalDate date,
        ReportData.Summary summary,
        BigDecimal collected,
        BigDecimal unpaid,
        List<OrderRow> orders,
        List<BestSeller> bestSellers,
        List<HourlySales> hourlySales,
        List<StatusCount> statusCounts,
        List<PaymentMethodCount> paymentMethodCounts,
        List<ExpenseLine> expenses) {

    public record OrderRow(Long id, String orderNumber, LocalDateTime createdAt,
                           String customerName, String items, BigDecimal total,
                           PaymentStatus paymentStatus, OrderStatus orderStatus) {
    }

    public record BestSeller(Long productId, String name, long units, BigDecimal revenue,
                             int currentStock, int minStockAlert) {
        public boolean isLowStock() {
            return currentStock <= minStockAlert;
        }
    }

    public record HourlySales(int hour, long orders, BigDecimal revenue) {
        public String label() {
            return "%02d:00".formatted(hour);
        }
    }

    public record StatusCount(OrderStatus status, long count) {
    }

    public record PaymentMethodCount(PaymentMethod method, long count) {
    }

    public record ExpenseLine(String title, String category, BigDecimal amount) {
    }

    public List<String> hourlyLabels() {
        return hourlySales.stream().map(HourlySales::label).toList();
    }

    public List<BigDecimal> hourlyRevenue() {
        return hourlySales.stream().map(HourlySales::revenue).toList();
    }
}
