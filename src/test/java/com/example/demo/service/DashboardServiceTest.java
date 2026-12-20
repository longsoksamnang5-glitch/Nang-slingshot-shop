package com.example.demo.service;

import com.example.demo.dto.DashboardStats;
import com.example.demo.enums.OrderStatus;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.ExpenseRepository;
import com.example.demo.Repository.OrderItemRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.Repository.StockTransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private StockTransactionRepository stockTransactionRepository;

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void calculatesDashboardMetricsUsingEveryNonCancelledOrder() {
        List<OrderStatus> saleStatuses = ReportService.SALE_STATUSES;
        assertEquals(List.of(
                OrderStatus.PENDING,
                OrderStatus.CONFIRMED,
                OrderStatus.PROCESSING,
                OrderStatus.SHIPPED,
                OrderStatus.DELIVERED), saleStatuses);
        when(productRepository.count()).thenReturn(12L);
        when(orderRepository.count()).thenReturn(20L);
        when(customerRepository.count()).thenReturn(8L);
        when(orderRepository.sumRevenue(saleStatuses)).thenReturn(new BigDecimal("99.50"));
        when(paymentRepository.sumCollectedForOrdersInStatuses(saleStatuses))
                .thenReturn(new BigDecimal("85.00"));
        when(orderItemRepository.sumCost(saleStatuses)).thenReturn(new BigDecimal("25.00"));
        when(expenseRepository.sumAllExpenses()).thenReturn(new BigDecimal("4.50"));
        when(productRepository.countLowStock()).thenReturn(2L);
        when(productRepository.countOutOfStock()).thenReturn(1L);

        DashboardStats stats = dashboardService.getStats();

        assertEquals(12L, stats.totalProducts());
        assertEquals(20L, stats.totalOrders());
        assertEquals(8L, stats.totalCustomers());
        assertEquals(0, new BigDecimal("99.50").compareTo(stats.totalRevenue()));
        assertEquals(0, new BigDecimal("85.00").compareTo(stats.collected()));
        assertEquals(0, new BigDecimal("14.50").compareTo(stats.unpaid()));
        assertEquals(0, new BigDecimal("25.00").compareTo(stats.costOfGoods()));
        assertEquals(0, new BigDecimal("4.50").compareTo(stats.totalExpenses()));
        assertEquals(0, new BigDecimal("70.00").compareTo(stats.netProfit()));
        assertEquals(2L, stats.lowStockProducts());
        assertEquals(1L, stats.outOfStockProducts());
        verify(orderRepository).sumRevenue(saleStatuses);
        verify(paymentRepository).sumCollectedForOrdersInStatuses(saleStatuses);
        verify(orderItemRepository).sumCost(saleStatuses);
    }

    @Test
    void treatsMissingFinancialTotalsAsZeroWhenThereAreNoSalesOrExpenses() {
        when(orderRepository.sumRevenue(ReportService.SALE_STATUSES)).thenReturn(null);
        when(paymentRepository.sumCollectedForOrdersInStatuses(ReportService.SALE_STATUSES)).thenReturn(null);
        when(orderItemRepository.sumCost(ReportService.SALE_STATUSES)).thenReturn(null);
        when(expenseRepository.sumAllExpenses()).thenReturn(null);

        DashboardStats stats = dashboardService.getStats();

        assertEquals(0, BigDecimal.ZERO.compareTo(stats.totalRevenue()));
        assertEquals(0, BigDecimal.ZERO.compareTo(stats.collected()));
        assertEquals(0, BigDecimal.ZERO.compareTo(stats.unpaid()));
        assertEquals(0, BigDecimal.ZERO.compareTo(stats.costOfGoods()));
        assertEquals(0, BigDecimal.ZERO.compareTo(stats.totalExpenses()));
        assertEquals(0, BigDecimal.ZERO.compareTo(stats.netProfit()));
    }
}
