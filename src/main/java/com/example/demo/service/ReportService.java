package com.example.demo.service;

import com.example.demo.dto.ExpenseRow;
import com.example.demo.dto.ReportData;
import com.example.demo.dto.SaleItemRow;
import com.example.demo.dto.SaleRow;
import com.example.demo.enums.OrderStatus;
import com.example.demo.Repository.ExpenseRepository;
import com.example.demo.Repository.OrderItemRepository;
import com.example.demo.Repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ReportService {

    /** Every order except a cancelled one counts as revenue and cost of goods. */
    public static final List<OrderStatus> SALE_STATUSES = List.of(
            OrderStatus.PENDING, OrderStatus.CONFIRMED, OrderStatus.PROCESSING,
            OrderStatus.SHIPPED, OrderStatus.DELIVERED);

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    /** Running totals for one day or one month. */
    private static final class Totals {
        long orders;
        BigDecimal revenue = ZERO;
        BigDecimal cost = ZERO;
        BigDecimal expenses = ZERO;
    }

    private static final class ProductTotals {
        final String name;
        long quantity;
        BigDecimal revenue = ZERO;
        BigDecimal cost = ZERO;

        ProductTotals(String name) {
            this.name = name;
        }
    }

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ExpenseRepository expenseRepository;

    public ReportService(OrderRepository orderRepository,
                         OrderItemRepository orderItemRepository,
                         ExpenseRepository expenseRepository) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.expenseRepository = expenseRepository;
    }

    /**
     * Builds the report for the days from..to (both included).
     * topLimit is the number of best-selling products to return.
     */
    @Transactional(readOnly = true)
    public ReportData build(LocalDate from, LocalDate to, int topLimit) {
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("The start date must not be after the end date");
        }
        LocalDateTime rangeStart = from.atStartOfDay();
        LocalDateTime rangeEnd = to.plusDays(1).atStartOfDay();

        List<SaleRow> sales = orderRepository.findSaleRows(SALE_STATUSES, rangeStart, rangeEnd);
        List<SaleItemRow> items = orderItemRepository.findSaleItemRows(SALE_STATUSES, rangeStart, rangeEnd);
        List<ExpenseRow> expenseRows = expenseRepository.findRows(from, to);

        // Every day and month of the range exists, even when nothing was sold
        Map<LocalDate, Totals> days = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            days.put(d, new Totals());
        }
        Map<YearMonth, Totals> months = new LinkedHashMap<>();
        YearMonth lastMonth = YearMonth.from(to);
        for (YearMonth m = YearMonth.from(from); !m.isAfter(lastMonth); m = m.plusMonths(1)) {
            months.put(m, new Totals());
        }

        // Sales
        BigDecimal revenue = ZERO;
        long orderCount = 0;
        for (SaleRow row : sales) {
            LocalDate day = row.createdAt().toLocalDate();
            Totals dayTotals = days.get(day);
            Totals monthTotals = months.get(YearMonth.from(day));
            if (dayTotals == null || monthTotals == null) {
                continue;
            }
            dayTotals.orders++;
            dayTotals.revenue = dayTotals.revenue.add(row.total());
            monthTotals.orders++;
            monthTotals.revenue = monthTotals.revenue.add(row.total());
            revenue = revenue.add(row.total());
            orderCount++;
        }

        // Items: cost of goods and best sellers
        BigDecimal costOfGoods = ZERO;
        long unitsSold = 0;
        Map<Long, ProductTotals> products = new LinkedHashMap<>();
        for (SaleItemRow row : items) {
            Totals monthTotals = months.get(YearMonth.from(row.createdAt().toLocalDate()));
            if (monthTotals == null) {
                continue;
            }
            BigDecimal cost = row.unitCost().multiply(BigDecimal.valueOf(row.quantity()));
            monthTotals.cost = monthTotals.cost.add(cost);
            costOfGoods = costOfGoods.add(cost);
            unitsSold += row.quantity();

            ProductTotals p = products.computeIfAbsent(row.productId(), id -> new ProductTotals(row.productName()));
            p.quantity += row.quantity();
            p.revenue = p.revenue.add(row.lineTotal());
            p.cost = p.cost.add(cost);
        }

        // Expenses
        BigDecimal expensesTotal = ZERO;
        Map<String, BigDecimal> byCategory = new HashMap<>();
        for (ExpenseRow row : expenseRows) {
            Totals monthTotals = months.get(YearMonth.from(row.date()));
            if (monthTotals == null) {
                continue;
            }
            monthTotals.expenses = monthTotals.expenses.add(row.amount());
            expensesTotal = expensesTotal.add(row.amount());
            String category = (row.category() == null || row.category().isBlank()) ? "Uncategorised" : row.category();
            byCategory.merge(category, row.amount(), BigDecimal::add);
        }

        BigDecimal grossProfit = revenue.subtract(costOfGoods);
        BigDecimal netProfit = grossProfit.subtract(expensesTotal);
        BigDecimal average = orderCount == 0
                ? ZERO
                : revenue.divide(BigDecimal.valueOf(orderCount), 2, RoundingMode.HALF_UP);

        List<ReportData.DailyPoint> daily = days.entrySet().stream()
                .map(e -> new ReportData.DailyPoint(e.getKey(), e.getValue().orders, e.getValue().revenue))
                .toList();

        List<ReportData.MonthlyPoint> monthly = months.entrySet().stream()
                .map(e -> {
                    Totals t = e.getValue();
                    return new ReportData.MonthlyPoint(e.getKey(), t.orders, t.revenue, t.cost, t.expenses,
                            t.revenue.subtract(t.cost).subtract(t.expenses));
                })
                .toList();

        List<ReportData.TopProduct> topProducts = products.entrySet().stream()
                .map(e -> {
                    ProductTotals p = e.getValue();
                    return new ReportData.TopProduct(e.getKey(), p.name, p.quantity, p.revenue,
                            p.revenue.subtract(p.cost));
                })
                .sorted(Comparator.comparingLong(ReportData.TopProduct::quantity).reversed()
                        .thenComparing(ReportData.TopProduct::revenue, Comparator.reverseOrder())
                        .thenComparing(ReportData.TopProduct::name))
                .limit(Math.max(topLimit, 0))
                .toList();

        List<ReportData.CategoryTotal> categories = byCategory.entrySet().stream()
                .map(e -> new ReportData.CategoryTotal(e.getKey(), e.getValue()))
                .sorted(Comparator.comparing(ReportData.CategoryTotal::amount).reversed()
                        .thenComparing(ReportData.CategoryTotal::category))
                .toList();

        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : OrderStatus.values()) {
            counts.put(status, 0L);
        }
        for (Object[] row : orderRepository.countByStatusBetween(rangeStart, rangeEnd)) {
            counts.put((OrderStatus) row[0], ((Number) row[1]).longValue());
        }
        List<ReportData.StatusCount> statusCounts = counts.entrySet().stream()
                .map(e -> new ReportData.StatusCount(e.getKey(), e.getValue()))
                .toList();

        return new ReportData(from, to,
                new ReportData.Summary(revenue, costOfGoods, grossProfit, expensesTotal, netProfit,
                        orderCount, unitsSold, average),
                daily, monthly, topProducts, categories, statusCounts);
    }
}