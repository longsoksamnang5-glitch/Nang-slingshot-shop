package com.example.demo.service;

import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.StockTransaction;
import com.example.demo.Entity.Supplier;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.Repository.StockTransactionRepository;
import com.example.demo.Repository.SupplierRepository;
import com.example.demo.dto.StockAdjustForm;
import com.example.demo.dto.StockInForm;
import com.example.demo.dto.StockOutForm;
import com.example.demo.dto.StockResult;
import com.example.demo.enums.StockMovementType;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private StockTransactionRepository stockTransactionRepository;

    @Mock
    private SupplierRepository supplierRepository;

    @Mock
    private AuditService auditService;

    private StockService stockService;

    @BeforeEach
    void setUp() {
        stockService = new StockService(
                productRepository, stockTransactionRepository, supplierRepository, auditService);
    }

    @Test
    void stockInLocksProductRecordsMovementAndUpdatesWeightedAverageCost() {
        Product product = productWithStock(10, "4.00");
        Supplier supplier = new Supplier();
        supplier.setId(2L);
        supplier.setName("Supplier");
        LocalDate movementDate = LocalDate.of(2026, 12, 1);
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));
        when(supplierRepository.findById(2L)).thenReturn(Optional.of(supplier));

        StockResult result = stockService.stockIn(stockInForm(5, "7.00", movementDate), "admin");

        assertEquals(15, result.newQuantity());
        assertEquals(0, new BigDecimal("5.00").compareTo(product.getCostPrice()));
        verify(productRepository).findByIdForUpdate(1L);
        ArgumentCaptor<StockTransaction> transaction = ArgumentCaptor.forClass(StockTransaction.class);
        verify(stockTransactionRepository).save(transaction.capture());
        assertEquals(StockMovementType.STOCK_IN, transaction.getValue().getType());
        assertEquals(5, transaction.getValue().getQuantity());
        assertEquals(10, transaction.getValue().getPreviousQuantity());
        assertEquals(15, transaction.getValue().getNewQuantity());
        assertEquals(movementDate, transaction.getValue().getMovementDate());
        assertEquals(supplier, transaction.getValue().getSupplier());
        assertEquals("admin", transaction.getValue().getPerformedBy());
    }

    @Test
    void auctionOpeningStockCreatesOneLedgeredUnitWithoutSupplier() {
        Product product = productWithStock(0, "0.00");
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));

        StockResult result = stockService.recordAuctionOpeningStock(1L, "staff");

        assertEquals(1, result.newQuantity());
        ArgumentCaptor<StockTransaction> transaction = ArgumentCaptor.forClass(StockTransaction.class);
        verify(stockTransactionRepository).save(transaction.capture());
        assertEquals(StockMovementType.STOCK_IN, transaction.getValue().getType());
        assertEquals(1, transaction.getValue().getQuantity());
        assertEquals(0, transaction.getValue().getPreviousQuantity());
        assertEquals(1, transaction.getValue().getNewQuantity());
        assertNull(transaction.getValue().getSupplier());
        assertEquals("staff", transaction.getValue().getPerformedBy());
    }

    @Test
    void reductionThatWouldMakeStockNegativeDoesNotWriteAnything() {
        Product product = productWithStock(3, "4.00");
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> stockService.reduce(stockOutForm(4, StockMovementType.DAMAGED, "Torn"), "admin"));

        assertEquals(3, product.getStockQuantity());
        assertTrue(exception.getMessage().contains("Not enough stock"));
        verify(productRepository).findByIdForUpdate(1L);
        verify(productRepository, never()).save(any(Product.class));
        verifyNoInteractions(stockTransactionRepository);
    }

    @Test
    void stockOutRejectsInvalidQuantityOrMissingReasonBeforeLockingProduct() {
        StockOutForm invalidQuantity = stockOutForm(-1, StockMovementType.STOCK_OUT, "Manual correction");
        StockOutForm missingReason = stockOutForm(1, StockMovementType.STOCK_OUT, "  ");

        assertThrows(BusinessException.class, () -> stockService.reduce(invalidQuantity, "admin"));
        assertThrows(BusinessException.class, () -> stockService.reduce(missingReason, "admin"));

        verifyNoInteractions(productRepository, stockTransactionRepository);
    }

    @Test
    void countCorrectionRecordsTheExactBeforeAndAfterQuantities() {
        Product product = productWithStock(8, "4.00");
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));
        StockAdjustForm form = new StockAdjustForm();
        form.setProductId(1L);
        form.setNewQuantity(5);
        form.setReason("Physical count");

        StockResult result = stockService.adjust(form, "staff");

        assertEquals(5, result.newQuantity());
        ArgumentCaptor<StockTransaction> transaction = ArgumentCaptor.forClass(StockTransaction.class);
        verify(stockTransactionRepository).save(transaction.capture());
        assertEquals(StockMovementType.ADJUSTMENT, transaction.getValue().getType());
        assertEquals(3, transaction.getValue().getQuantity());
        assertEquals(8, transaction.getValue().getPreviousQuantity());
        assertEquals(5, transaction.getValue().getNewQuantity());
        assertEquals("Physical count", transaction.getValue().getReason());
        assertEquals("staff", transaction.getValue().getPerformedBy());
    }

    @Test
    void countCorrectionRejectsNegativeCountAndMissingReason() {
        StockAdjustForm negativeCount = new StockAdjustForm();
        negativeCount.setProductId(1L);
        negativeCount.setNewQuantity(-1);
        negativeCount.setReason("Count");
        StockAdjustForm missingReason = new StockAdjustForm();
        missingReason.setProductId(1L);
        missingReason.setNewQuantity(0);
        missingReason.setReason(" ");

        assertThrows(BusinessException.class, () -> stockService.adjust(negativeCount, "admin"));
        assertThrows(BusinessException.class, () -> stockService.adjust(missingReason, "admin"));

        verifyNoInteractions(productRepository, stockTransactionRepository);
    }

    @Test
    void deductsOrderStockOnlyOnce() {
        Product product = productWithStock(8, "4.00");
        Order order = orderWithItems(false, orderItem(product, 3));
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));

        stockService.deductForOrder(order, "admin");
        stockService.deductForOrder(order, "admin");

        assertEquals(5, product.getStockQuantity());
        assertTrue(order.isStockDeducted());
        verify(productRepository, times(1)).findByIdForUpdate(1L);
        verify(productRepository, times(1)).save(product);
        verify(stockTransactionRepository, times(1)).save(any(StockTransaction.class));
    }

    @Test
    void restoresOrderStockOnlyOnce() {
        Product product = productWithStock(5, "4.00");
        Order order = orderWithItems(true, orderItem(product, 3));
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(product));

        stockService.restoreForOrder(order, "admin");
        stockService.restoreForOrder(order, "admin");

        assertEquals(8, product.getStockQuantity());
        assertFalse(order.isStockDeducted());
        verify(productRepository, times(1)).findByIdForUpdate(1L);
        verify(productRepository, times(1)).save(product);
        verify(stockTransactionRepository, times(1)).save(any(StockTransaction.class));
    }

    @Test
    void orderDeductionDoesNotWriteAnyStockWhenOneItemIsShort() {
        Product availableProduct = productWithStock(5, "4.00");
        Product shortProduct = productWithStock(1, "6.00");
        shortProduct.setId(2L);
        Order order = orderWithItems(false,
                orderItem(availableProduct, 2),
                orderItem(shortProduct, 2));
        when(productRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(availableProduct));
        when(productRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(shortProduct));

        assertThrows(BusinessException.class, () -> stockService.deductForOrder(order, "admin"));

        assertEquals(5, availableProduct.getStockQuantity());
        assertEquals(1, shortProduct.getStockQuantity());
        assertFalse(order.isStockDeducted());
        verify(productRepository, never()).save(any(Product.class));
        verifyNoInteractions(stockTransactionRepository);
    }

    private static Product productWithStock(int quantity, String cost) {
        Product product = new Product();
        product.setId(1L);
        product.setName("Test Product");
        product.setSku("TEST-1");
        product.setStockQuantity(quantity);
        product.setCostPrice(new BigDecimal(cost));
        product.setMinStockAlert(5);
        return product;
    }

    private static Order orderWithItems(boolean stockDeducted, OrderItem... items) {
        Order order = new Order();
        order.setOrderNumber("ORD-TEST");
        order.setStockDeducted(stockDeducted);
        for (OrderItem item : items) {
            order.addItem(item);
        }
        return order;
    }

    private static OrderItem orderItem(Product product, int quantity) {
        OrderItem item = new OrderItem();
        item.setProduct(product);
        item.setQuantity(quantity);
        return item;
    }

    private static StockInForm stockInForm(int quantity, String unitCost, LocalDate movementDate) {
        StockInForm form = new StockInForm();
        form.setProductId(1L);
        form.setSupplierId(2L);
        form.setQuantity(quantity);
        form.setUnitCost(new BigDecimal(unitCost));
        form.setMovementDate(movementDate);
        form.setUpdateCostPrice(true);
        form.setNote("Purchase");
        return form;
    }

    private static StockOutForm stockOutForm(int quantity, StockMovementType type, String reason) {
        StockOutForm form = new StockOutForm();
        form.setProductId(1L);
        form.setQuantity(quantity);
        form.setType(type);
        form.setReason(reason);
        return form;
    }
}
