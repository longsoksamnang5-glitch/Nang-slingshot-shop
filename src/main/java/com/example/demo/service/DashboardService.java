package com.example.demo.service;

import com.example.demo.dto.DashboardStats;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.StockTransaction;
import com.example.demo.enums.OrderStatus;
import com.example.demo.Repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class DashboardService {

    /** The same list the reports use. */
    private static final List<OrderStatus> SALE_STATUSES = ReportService.SALE_STATUSES;

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final CustomerRepository customerRepository;
    private final ExpenseRepository expenseRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final PaymentRepository paymentRepository;

    public DashboardService(ProductRepository productRepository,
                            OrderRepository orderRepository,
                            OrderItemRepository orderItemRepository,
                            CustomerRepository customerRepository,
                            ExpenseRepository expenseRepository,
                            StockTransactionRepository stockTransactionRepository,
                            PaymentRepository paymentRepository) {
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.customerRepository = customerRepository;
        this.expenseRepository = expenseRepository;
        this.stockTransactionRepository = stockTransactionRepository;
        this.paymentRepository = paymentRepository;
    }

    @Transactional(readOnly = true)
    public DashboardStats getStats() {
        BigDecimal revenue = nz(orderRepository.sumRevenue(SALE_STATUSES));
        BigDecimal collected = nz(paymentRepository.sumCollectedForOrdersInStatuses(SALE_STATUSES));
        BigDecimal unpaid = revenue.subtract(collected);
        BigDecimal costOfGoods = nz(orderItemRepository.sumCost(SALE_STATUSES));
        BigDecimal expenses = nz(expenseRepository.sumAllExpenses());

        // Net profit = revenue - cost of the goods sold - business expenses
        BigDecimal netProfit = revenue.subtract(costOfGoods).subtract(expenses);

        return new DashboardStats(
                productRepository.count(),
                orderRepository.count(),
                customerRepository.count(),
                revenue,
                collected,
                unpaid,
                costOfGoods,
                expenses,
                netProfit,
                productRepository.countLowStock(),
                productRepository.countOutOfStock());
    }

    @Transactional(readOnly = true)
    public List<Order> getRecentOrders() {
        return orderRepository.findTop5ByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<StockTransaction> getRecentActivities() {
        return stockTransactionRepository.findTop5ByOrderByCreatedAtDesc();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}