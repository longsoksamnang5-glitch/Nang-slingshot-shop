package com.example.demo.service;

import com.example.demo.Entity.Expense;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.Product;
import com.example.demo.dto.DailyReportData;
import com.example.demo.dto.ReportData;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.Repository.ExpenseRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.Repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
public class DailyReportService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);

    private final ReportService reportService;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;
    private final ProductRepository productRepository;

    public DailyReportService(ReportService reportService,
                              OrderRepository orderRepository,
                              PaymentRepository paymentRepository,
                              ExpenseRepository expenseRepository,
                              ProductRepository productRepository) {
        this.reportService = reportService;
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.expenseRepository = expenseRepository;
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public DailyReportData build(LocalDate date) {
        ReportData report = reportService.build(date, date, Integer.MAX_VALUE);
        var rangeStart = date.atStartOfDay();
        var rangeEnd = date.plusDays(1).atStartOfDay();

        List<Order> orders = orderRepository.findDailyReportOrders(
                        ReportService.SALE_STATUSES, rangeStart, rangeEnd).stream()
                .filter(order -> ReportService.SALE_STATUSES.contains(order.getStatus())
                        && !order.getCreatedAt().isBefore(rangeStart)
                        && order.getCreatedAt().isBefore(rangeEnd))
                .toList();
        Map<Long, PaymentStatus> paymentStatuses = paymentStatuses(orders);
        List<DailyReportData.OrderRow> orderRows = orders.stream()
                .map(order -> new DailyReportData.OrderRow(
                        order.getId(),
                        order.getOrderNumber(),
                        order.getCreatedAt(),
                        order.getCustomer().getFullName(),
                        order.getItems().stream()
                                .map(item -> item.getProductName() + " × " + item.getQuantity())
                                .collect(Collectors.joining(", ")),
                        order.getTotalAmount(),
                        paymentStatuses.getOrDefault(order.getId(), PaymentStatus.UNPAID),
                        order.getStatus()))
                .toList();

        List<DailyReportData.HourlySales> hourlySales = hourlySales(orders);
        List<DailyReportData.StatusCount> statusCounts = statusCounts(orders);
        List<DailyReportData.PaymentMethodCount> paymentMethodCounts = paymentMethodCounts(orders);
        List<DailyReportData.BestSeller> bestSellers = bestSellers(report.topProducts());

        List<DailyReportData.ExpenseLine> expenses = expenseRepository
                .findByExpenseDateOrderByIdAsc(date).stream()
                .map(DailyReportService::expenseLine)
                .toList();

        BigDecimal collected = nz(paymentRepository.sumPaidBetween(
                PaymentStatus.PAID, rangeStart, rangeEnd));
        BigDecimal unpaid = report.summary().revenue().subtract(collected);

        return new DailyReportData(date, report.summary(), collected, unpaid, orderRows,
                bestSellers, hourlySales, statusCounts, paymentMethodCounts, expenses);
    }

    private Map<Long, PaymentStatus> paymentStatuses(List<Order> orders) {
        if (orders.isEmpty()) {
            return Map.of();
        }
        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        Map<Long, PaymentStatus> statuses = new HashMap<>();
        for (Object[] row : paymentRepository.findStatusesByOrderIds(orderIds)) {
            statuses.putIfAbsent((Long) row[0], (PaymentStatus) row[1]);
        }
        return statuses;
    }

    private static List<DailyReportData.HourlySales> hourlySales(List<Order> orders) {
        List<BigDecimal> revenue = new ArrayList<>(java.util.Collections.nCopies(24, ZERO));
        long[] counts = new long[24];
        for (Order order : orders) {
            int hour = order.getCreatedAt().getHour();
            revenue.set(hour, revenue.get(hour).add(order.getTotalAmount()));
            counts[hour]++;
        }
        return IntStream.range(0, 24)
                .mapToObj(hour -> new DailyReportData.HourlySales(hour, counts[hour], revenue.get(hour)))
                .toList();
    }

    private static List<DailyReportData.StatusCount> statusCounts(List<Order> orders) {
        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
        for (OrderStatus status : ReportService.SALE_STATUSES) {
            counts.put(status, 0L);
        }
        for (Order order : orders) {
            counts.merge(order.getStatus(), 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .map(entry -> new DailyReportData.StatusCount(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static List<DailyReportData.PaymentMethodCount> paymentMethodCounts(List<Order> orders) {
        Map<PaymentMethod, Long> counts = new EnumMap<>(PaymentMethod.class);
        for (PaymentMethod method : PaymentMethod.values()) {
            counts.put(method, 0L);
        }
        for (Order order : orders) {
            counts.merge(order.getPaymentMethod(), 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .map(entry -> new DailyReportData.PaymentMethodCount(entry.getKey(), entry.getValue()))
                .toList();
    }

    private List<DailyReportData.BestSeller> bestSellers(List<ReportData.TopProduct> topProducts) {
        if (topProducts.isEmpty()) {
            return List.of();
        }
        Map<Long, Product> products = new HashMap<>();
        for (Product product : productRepository.findAllById(
                topProducts.stream().map(ReportData.TopProduct::productId).toList())) {
            products.put(product.getId(), product);
        }
        return topProducts.stream()
                .map(sale -> {
                    Product product = products.get(sale.productId());
                    if (product == null) {
                        throw new IllegalStateException(
                                "Product " + sale.productId() + " is missing from a daily sales report");
                    }
                    return new DailyReportData.BestSeller(sale.productId(), sale.name(), sale.quantity(),
                            sale.revenue(), product.getStockQuantity(), product.getMinStockAlert());
                })
                .toList();
    }

    private static DailyReportData.ExpenseLine expenseLine(Expense expense) {
        return new DailyReportData.ExpenseLine(expense.getTitle(), expense.getCategory(), expense.getAmount());
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }
}
