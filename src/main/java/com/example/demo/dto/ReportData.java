package com.example.demo.dto;

import com.example.demo.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public record ReportData(
        LocalDate from,
        LocalDate to,
        Summary summary,
        List<DailyPoint> daily,
        List<MonthlyPoint> monthly,
        List<TopProduct> topProducts,
        List<CategoryTotal> expensesByCategory,
        List<StatusCount> statusCounts) {

    private static final DateTimeFormatter DAY_FORMAT = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    public record Summary(BigDecimal revenue, BigDecimal costOfGoods, BigDecimal grossProfit,
                          BigDecimal expenses, BigDecimal netProfit,
                          long orders, long unitsSold, BigDecimal averageOrderValue) {
    }

    public record DailyPoint(LocalDate date, long orders, BigDecimal revenue) {
    }

    public record MonthlyPoint(YearMonth month, long orders, BigDecimal revenue,
                               BigDecimal costOfGoods, BigDecimal expenses, BigDecimal netProfit) {
        public String label() {
            return month.format(MONTH_FORMAT);
        }
    }

    public record TopProduct(Long productId, String name, long quantity, BigDecimal revenue, BigDecimal profit) {
    }

    public record CategoryTotal(String category, BigDecimal amount) {
    }

    public record StatusCount(OrderStatus status, long count) {
    }

    // ---------------------------------------------------- lists for the charts

    public List<String> dailyLabels() {
        return daily.stream().map(d -> d.date().format(DAY_FORMAT)).toList();
    }

    public List<BigDecimal> dailyRevenue() {
        return daily.stream().map(DailyPoint::revenue).toList();
    }

    public List<String> monthLabels() {
        return monthly.stream().map(MonthlyPoint::label).toList();
    }

    public List<BigDecimal> monthRevenue() {
        return monthly.stream().map(MonthlyPoint::revenue).toList();
    }

    public List<BigDecimal> monthProfit() {
        return monthly.stream().map(MonthlyPoint::netProfit).toList();
    }

    public List<String> topProductNames() {
        return topProducts.stream().map(TopProduct::name).toList();
    }

    public List<Long> topProductQuantities() {
        return topProducts.stream().map(TopProduct::quantity).toList();
    }

    public List<String> expenseCategoryNames() {
        return expensesByCategory.stream().map(CategoryTotal::category).toList();
    }

    public List<BigDecimal> expenseCategoryAmounts() {
        return expensesByCategory.stream().map(CategoryTotal::amount).toList();
    }
}