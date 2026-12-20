package com.example.demo.service;

import com.example.demo.Entity.Customer;
import com.example.demo.Entity.Expense;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.ExpenseRepository;
import com.example.demo.Repository.OrderItemRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.Repository.PaymentRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.DailyReportData;
import com.example.demo.dto.ExpenseRow;
import com.example.demo.dto.SaleItemRow;
import com.example.demo.dto.SaleRow;
import com.example.demo.enums.OrderStatus;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.enums.ProductStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DailyReportServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private ExpenseRepository expenseRepository;
    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private ProductRepository productRepository;

    private DailyReportService dailyReportService;

    @BeforeEach
    void setUp() {
        ReportService reportService = new ReportService(
                orderRepository, orderItemRepository, expenseRepository);
        dailyReportService = new DailyReportService(reportService, orderRepository,
                paymentRepository, expenseRepository, productRepository);
    }

    @Test
    void emptyDayHasZeroTotalsAndAllTwentyFourZeroHourBuckets() {
        LocalDate date = LocalDate.of(2026, 12, 8);
        stubReportData(date, List.of(), List.of(), List.of());
        when(orderRepository.findDailyReportOrders(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay()))).thenReturn(List.of());
        when(paymentRepository.sumPaidBetween(PaymentStatus.PAID,
                date.atStartOfDay(), date.plusDays(1).atStartOfDay())).thenReturn(null);

        DailyReportData report = dailyReportService.build(date);

        assertEquals(0L, report.summary().orders());
        assertEquals(0L, report.summary().unitsSold());
        assertMoney("0.00", report.summary().revenue());
        assertMoney("0.00", report.summary().costOfGoods());
        assertMoney("0.00", report.summary().grossProfit());
        assertMoney("0.00", report.summary().expenses());
        assertMoney("0.00", report.summary().netProfit());
        assertMoney("0.00", report.summary().averageOrderValue());
        assertMoney("0.00", report.collected());
        assertMoney("0.00", report.unpaid());
        assertEquals(24, report.hourlySales().size());
        assertTrue(report.hourlySales().stream().allMatch(hour ->
                hour.orders() == 0 && hour.revenue().signum() == 0));
    }

    @Test
    void excludesCancelledOrdersAndCalculatesSharedSalesTotals() {
        LocalDate date = LocalDate.of(2026, 12, 8);
        LocalDateTime morning = date.atTime(9, 15);
        LocalDateTime afternoon = date.atTime(13, 30);
        Product product = product(11L, "Steel balls", 2);
        Order pending = order(1L, "ORD-1", morning, OrderStatus.PENDING,
                PaymentMethod.CASH_ON_DELIVERY, "20.00", product, 2);
        Order confirmed = order(2L, "ORD-2", afternoon, OrderStatus.CONFIRMED,
                PaymentMethod.BANK_TRANSFER, "30.00", product, 3);
        Order cancelled = order(3L, "ORD-CANCELLED", date.atTime(15, 0), OrderStatus.CANCELLED,
                PaymentMethod.CASH_ON_DELIVERY, "99.00", product, 10);
        stubReportData(date,
                List.of(new SaleRow(morning, new BigDecimal("20.00")),
                        new SaleRow(afternoon, new BigDecimal("30.00"))),
                List.of(
                        new SaleItemRow(morning, 11L, "Steel balls", 2,
                                new BigDecimal("20.00"), new BigDecimal("4.00")),
                        new SaleItemRow(afternoon, 11L, "Steel balls", 3,
                                new BigDecimal("30.00"), new BigDecimal("4.00"))),
                List.of(new ExpenseRow(date, "Packaging", new BigDecimal("5.00"))));
        when(orderRepository.findDailyReportOrders(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(pending, confirmed, cancelled));
        when(paymentRepository.findStatusesByOrderIds(List.of(1L, 2L)))
                .thenReturn(List.<Object[]>of(new Object[]{1L, PaymentStatus.UNPAID},
                        new Object[]{2L, PaymentStatus.PAID}));
        when(paymentRepository.sumPaidBetween(PaymentStatus.PAID,
                date.atStartOfDay(), date.plusDays(1).atStartOfDay()))
                .thenReturn(new BigDecimal("30.00"));
        when(expenseRepository.findByExpenseDateOrderByIdAsc(date))
                .thenReturn(List.of(expense("Packaging", "Supplies", "5.00")));
        when(productRepository.findAllById(any())).thenReturn(List.of(product));

        DailyReportData report = dailyReportService.build(date);

        assertEquals(2, report.orders().size());
        assertTrue(report.orders().stream().noneMatch(row -> row.id().equals(3L)));
        assertEquals(2L, report.summary().orders());
        assertEquals(5L, report.summary().unitsSold());
        assertMoney("50.00", report.summary().revenue());
        assertMoney("20.00", report.summary().costOfGoods());
        assertMoney("30.00", report.summary().grossProfit());
        assertMoney("5.00", report.summary().expenses());
        assertMoney("25.00", report.summary().netProfit());
        assertMoney("30.00", report.collected());
        assertMoney("20.00", report.unpaid());
        assertEquals(1, report.expenses().size());
        assertEquals("Packaging", report.expenses().get(0).title());
        assertEquals(5, report.bestSellers().get(0).units());
        assertEquals(2, report.bestSellers().get(0).currentStock());
        assertEquals(1, report.statusCounts().stream()
                .filter(row -> row.status() == OrderStatus.PENDING).findFirst().orElseThrow().count());
        assertEquals(1, report.paymentMethodCounts().stream()
                .filter(row -> row.method() == PaymentMethod.BANK_TRANSFER).findFirst().orElseThrow().count());
        assertMoney("20.00", report.hourlySales().get(9).revenue());
        assertMoney("30.00", report.hourlySales().get(13).revenue());
        assertTrue(report.statusCounts().stream().noneMatch(row -> row.status() == OrderStatus.CANCELLED));
        assertTrue(report.bestSellers().get(0).isLowStock());
        assertFalse(ReportService.SALE_STATUSES.contains(OrderStatus.CANCELLED));
        verify(orderRepository).findDailyReportOrders(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay()));
    }

    @Test
    void hourlyBucketsIncludeLateOrdersButExcludeTheFollowingMidnight() {
        LocalDate date = LocalDate.of(2026, 12, 8);
        LocalDateTime lastMinute = date.atTime(23, 59);
        LocalDateTime nextMidnight = date.plusDays(1).atStartOfDay();
        Order lastOrder = order(9L, "ORD-LAST", lastMinute, OrderStatus.SHIPPED,
                PaymentMethod.ABA_PAY, "12.00", product(15L, "Pouch", 4), 1);
        Order nextDayOrder = order(10L, "ORD-NEXT", nextMidnight, OrderStatus.PENDING,
                PaymentMethod.CASH_ON_DELIVERY, "99.00", product(16L, "Band", 8), 3);
        stubReportData(date,
                List.of(new SaleRow(lastMinute, new BigDecimal("12.00"))),
                List.of(new SaleItemRow(lastMinute, 15L, "Pouch", 1,
                        new BigDecimal("12.00"), new BigDecimal("5.00"))),
                List.of());
        when(orderRepository.findDailyReportOrders(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay())))
                .thenReturn(List.of(lastOrder, nextDayOrder));
        when(paymentRepository.findStatusesByOrderIds(List.of(9L)))
                .thenReturn(List.<Object[]>of(new Object[]{9L, PaymentStatus.UNPAID}));
        when(paymentRepository.sumPaidBetween(PaymentStatus.PAID,
                date.atStartOfDay(), date.plusDays(1).atStartOfDay())).thenReturn(BigDecimal.ZERO);
        when(expenseRepository.findByExpenseDateOrderByIdAsc(date)).thenReturn(List.of());
        when(productRepository.findAllById(any())).thenReturn(List.of(product(15L, "Pouch", 4)));

        DailyReportData report = dailyReportService.build(date);

        assertEquals(1, report.orders().size());
        assertMoney("12.00", report.hourlySales().get(23).revenue());
        assertEquals(1, report.hourlySales().get(23).orders());
        assertMoney("0.00", report.hourlySales().get(0).revenue());
        assertEquals(0, report.hourlySales().get(0).orders());
        verify(orderRepository).findDailyReportOrders(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay()));
        verify(orderRepository).findSaleRows(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay()));
    }

    private void stubReportData(LocalDate date, List<SaleRow> sales,
                                List<SaleItemRow> items, List<ExpenseRow> expenses) {
        when(orderRepository.findSaleRows(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay()))).thenReturn(sales);
        when(orderItemRepository.findSaleItemRows(eq(ReportService.SALE_STATUSES),
                eq(date.atStartOfDay()), eq(date.plusDays(1).atStartOfDay()))).thenReturn(items);
        when(expenseRepository.findRows(date, date)).thenReturn(expenses);
        when(orderRepository.countByStatusBetween(eq(date.atStartOfDay()),
                eq(date.plusDays(1).atStartOfDay()))).thenReturn(List.of());
    }

    private static Order order(Long id, String number, LocalDateTime time, OrderStatus status,
                               PaymentMethod method, String total, Product product, int quantity) {
        Customer customer = new Customer();
        customer.setFullName("Test customer");
        Order order = new Order();
        order.setId(id);
        order.setOrderNumber(number);
        ReflectionTestUtils.setField(order, "createdAt", time);
        order.setStatus(status);
        order.setPaymentMethod(method);
        order.setTotalAmount(new BigDecimal(total));
        order.setCustomer(customer);
        OrderItem item = new OrderItem();
        item.setProduct(product);
        item.setProductName(product.getName());
        item.setQuantity(quantity);
        order.addItem(item);
        return order;
    }

    private static Product product(Long id, String name, int currentStock) {
        Product product = new Product();
        product.setId(id);
        product.setName(name);
        product.setStatus(ProductStatus.ACTIVE);
        product.setStockQuantity(currentStock);
        product.setMinStockAlert(3);
        return product;
    }

    private static Expense expense(String title, String category, String amount) {
        Expense expense = new Expense();
        expense.setTitle(title);
        expense.setCategory(category);
        expense.setAmount(new BigDecimal(amount));
        return expense;
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
