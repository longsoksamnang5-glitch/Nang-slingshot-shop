package com.example.demo.service;

import com.example.demo.dto.InventorySummary;
import com.example.demo.dto.ProductOption;
import com.example.demo.dto.StockHistoryItem;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.StockTransaction;
import com.example.demo.enums.StockMovementType;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.Repository.StockTransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
public class InventoryService {

    private final ProductRepository productRepository;
    private final StockTransactionRepository stockTransactionRepository;

    public InventoryService(ProductRepository productRepository,
                            StockTransactionRepository stockTransactionRepository) {
        this.productRepository = productRepository;
        this.stockTransactionRepository = stockTransactionRepository;
    }

    @Transactional(readOnly = true)
    public InventorySummary getSummary() {
        Long units = productRepository.sumStockUnits();
        BigDecimal value = productRepository.sumInventoryCostValue();
        return new InventorySummary(
                productRepository.count(),
                units == null ? 0L : units,
                value == null ? BigDecimal.ZERO : value,
                productRepository.countLowStock(),
                productRepository.countOutOfStock());
    }

    @Transactional(readOnly = true)
    public List<Product> lowStockProducts() {
        return productRepository.findLowStockProducts();
    }

    @Transactional(readOnly = true)
    public List<Product> outOfStockProducts() {
        return productRepository.findOutOfStockProducts();
    }

    @Transactional(readOnly = true)
    public List<ProductOption> productOptions() {
        return productRepository.findAll(Sort.by("name")).stream()
                .map(p -> new ProductOption(p.getId(), p.getName(), p.getSku(),
                        p.getStockQuantity(), p.getCostPrice()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<StockHistoryItem> getHistory(Long productId, StockMovementType type, int page, int size) {
        long pid = productId == null ? 0L : productId;
        boolean filterType = type != null;
        StockMovementType typeValue = filterType ? type : StockMovementType.STOCK_IN;

        Pageable pageable = PageRequest.of(Math.max(page, 0), size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        return stockTransactionRepository.search(pid, filterType, typeValue, pageable)
                .map(this::toItem);
    }

    /** Stock movements caused by one order (deduction and restore), oldest first. */
    @Transactional(readOnly = true)
    public List<StockHistoryItem> getMovementsForOrder(Long orderId) {
        return stockTransactionRepository.findByOrderIdOrderByCreatedAtAscIdAsc(orderId).stream()
                .map(this::toItem)
                .toList();
    }

    private StockHistoryItem toItem(StockTransaction t) {
        LocalDate date = t.getMovementDate() != null ? t.getMovementDate() : t.getCreatedAt().toLocalDate();
        return new StockHistoryItem(
                t.getId(), date, t.getCreatedAt(),
                t.getProduct().getName(), t.getProduct().getSku(),
                t.getType(), t.getQuantity(), t.getPreviousQuantity(), t.getNewQuantity(),
                t.getUnitCost(),
                t.getSupplier() == null ? null : t.getSupplier().getName(),
                t.getOrder() == null ? null : t.getOrder().getOrderNumber(),
                t.getReason(), t.getPerformedBy());
    }
}