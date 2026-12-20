package com.example.demo.service;

import com.example.demo.dto.ExpenseRow;
import com.example.demo.dto.ReportData;
import com.example.demo.dto.SaleItemRow;
import com.example.demo.dto.SaleRow;
import com.example.demo.Repository.ExpenseRepository;
import com.example.demo.Repository.OrderItemRepository;
import com.example.demo.Repository.OrderRepository;
import com.example.demo.enums.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportService = new ReportService(orderRepository, orderItemRepository, expenseRepository);
    }

    @Test
    void buildsDailyMonthlyAndProfitTotalsAndFillsDaysWithoutSalesWithZero() {
        LocalDate from = LocalDate.of(2026, 3, 30);
        LocalDate to = LocalDate.of(2026, 4, 1);
        LocalDateTime marchSale = from.atTime(10, 0);
        LocalDateTime aprilSale = to.atTime(12, 0);

        when(orderRepository.findSaleRows(eq(ReportService.SALE_STATUSES), any(LocalDateTime.class),
                any(LocalDateTime.class)))
                .thenReturn(List.of(
                        new SaleRow(marchSale, new BigDecimal("100.00")),
                        new SaleRow(aprilSale, new BigDecimal("50.00"))));
        when(orderItemRepository.findSaleItemRows(eq(ReportService.SALE_STATUSES), any(LocalDateTime.class),
                any(LocalDateTime.class)))
                .thenReturn(List.of(
                        new SaleItemRow(marchSale, 1L, "Band", 2,
                                new BigDecimal("100.00"), new BigDecimal("15.00")),
                        new SaleItemRow(aprilSale, 2L, "Pouch", 1,
                                new BigDecimal("50.00"), new BigDecimal("20.00"))));
        when(expenseRepository.findRows(from, to))
                .thenReturn(List.of(
                        new ExpenseRow(from, "Shipping", new BigDecimal("10.00")),
                        new ExpenseRow(to, "Rent", new BigDecimal("5.00"))));
        when(orderRepository.countByStatusBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.<Object[]>of(
                        new Object[]{OrderStatus.CONFIRMED, 1L},
                        new Object[]{OrderStatus.PENDING, 1L}));

        ReportData report = reportService.build(from, to, 10);

        assertEquals(3, report.daily().size());
        assertEquals(from, report.daily().get(0).date());
        assertEquals(0, new BigDecimal("100.00").compareTo(report.daily().get(0).revenue()));
        assertEquals(0L, report.daily().get(1).orders());
        assertEquals(0, BigDecimal.ZERO.compareTo(report.daily().get(1).revenue()));
        assertEquals(to, report.daily().get(2).date());
        assertEquals(0, new BigDecimal("50.00").compareTo(report.daily().get(2).revenue()));

        assertEquals(2, report.monthly().size());
        assertEquals(YearMonth.from(from), report.monthly().get(0).month());
        assertEquals(0, new BigDecimal("60.00").compareTo(report.monthly().get(0).netProfit()));
        assertEquals(YearMonth.from(to), report.monthly().get(1).month());
        assertEquals(0, new BigDecimal("25.00").compareTo(report.monthly().get(1).netProfit()));

        assertEquals(0, new BigDecimal("150.00").compareTo(report.summary().revenue()));
        assertEquals(0, new BigDecimal("50.00").compareTo(report.summary().costOfGoods()));
        assertEquals(0, new BigDecimal("100.00").compareTo(report.summary().grossProfit()));
        assertEquals(0, new BigDecimal("15.00").compareTo(report.summary().expenses()));
        assertEquals(0, new BigDecimal("85.00").compareTo(report.summary().netProfit()));
        assertEquals(2L, report.summary().orders());
        assertEquals(3L, report.summary().unitsSold());
        assertEquals(0, new BigDecimal("75.00").compareTo(report.summary().averageOrderValue()));
        assertEquals("Band", report.topProducts().get(0).name());
        assertEquals(2L, report.topProducts().get(0).quantity());
        assertEquals(2, report.expensesByCategory().size());
        assertEquals(1L, report.statusCounts().stream()
                .filter(row -> row.status() == OrderStatus.PENDING)
                .findFirst().orElseThrow().count());

        verify(orderRepository).findSaleRows(eq(ReportService.SALE_STATUSES),
                eq(from.atStartOfDay()), eq(to.plusDays(1).atStartOfDay()));
        verify(orderItemRepository).findSaleItemRows(eq(ReportService.SALE_STATUSES),
                eq(from.atStartOfDay()), eq(to.plusDays(1).atStartOfDay()));
    }

    @Test
    void emptyRangeKeepsZeroValuedDailyAndMonthlyPoints() {
        LocalDate from = LocalDate.of(2026, 6, 1);
        LocalDate to = LocalDate.of(2026, 6, 3);
        when(orderRepository.findSaleRows(eq(ReportService.SALE_STATUSES), any(LocalDateTime.class),
                any(LocalDateTime.class))).thenReturn(List.of());
        when(orderItemRepository.findSaleItemRows(eq(ReportService.SALE_STATUSES), any(LocalDateTime.class),
                any(LocalDateTime.class))).thenReturn(List.of());
        when(expenseRepository.findRows(from, to)).thenReturn(List.of());
        when(orderRepository.countByStatusBetween(any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of());

        ReportData report = reportService.build(from, to, 10);

        assertEquals(3, report.daily().size());
        assertEquals(1, report.monthly().size());
        assertEquals(0, report.daily().stream().map(ReportData.DailyPoint::revenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add).signum());
        assertEquals(0, report.monthly().get(0).revenue().signum());
        assertEquals(0, report.monthly().get(0).netProfit().signum());
        assertEquals(0, report.summary().netProfit().signum());
        assertEquals(0L, report.summary().orders());
        assertEquals(0L, report.summary().unitsSold());
    }

    @Test
    void rejectsDateRangesWhereStartIsAfterEnd() {
        assertThrows(IllegalArgumentException.class,
                () -> reportService.build(LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 1), 10));
    }
}
