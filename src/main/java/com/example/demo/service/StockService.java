package com.example.demo.service;

import com.example.demo.dto.StockAdjustForm;
import com.example.demo.dto.StockInForm;
import com.example.demo.dto.StockOutForm;
import com.example.demo.dto.StockResult;
import com.example.demo.Entity.Order;
import com.example.demo.Entity.OrderItem;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.StockTransaction;
import com.example.demo.Entity.Supplier;
import com.example.demo.enums.StockMovementType;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.Repository.StockTransactionRepository;
import com.example.demo.Repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class StockService {

    private static final Set<StockMovementType> MANUAL_REDUCTIONS = Set.of(
            StockMovementType.STOCK_OUT, StockMovementType.DAMAGED, StockMovementType.LOST);

    private final ProductRepository productRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final SupplierRepository supplierRepository;
    private final AuditService auditService;

    public StockService(ProductRepository productRepository,
                        StockTransactionRepository stockTransactionRepository,
                        SupplierRepository supplierRepository,
                        AuditService auditService) {
        this.productRepository = productRepository;
        this.stockTransactionRepository = stockTransactionRepository;
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------ Stock In

    @Transactional
    public StockResult recordAuctionOpeningStock(Long productId, String username) {
        Product product = lockProduct(productId);
        if (product.getStockQuantity() != 0) {
            throw new BusinessException("Auction opening stock can only be recorded for a new item");
        }
        StockResult result = applyChange(product, StockMovementType.STOCK_IN, 1,
                null, null, null, "Opening stock for auction item", LocalDate.now(), username);
        auditService.log(username, "STOCK_IN", "Product", product.getId(),
                product.getName() + " +1 opening stock for auction");
        return result;
    }

    @Transactional
    public StockResult stockIn(StockInForm form, String username) {
        if (form.getQuantity() == null || form.getQuantity() <= 0) {
            throw new BusinessException("Quantity must be at least 1");
        }
        if (form.getUnitCost() == null || form.getUnitCost().signum() < 0) {
            throw new BusinessException("Purchase cost cannot be negative");
        }
        if (form.getMovementDate() == null) {
            throw new BusinessException("Date is required");
        }
        if (form.getSupplierId() == null) {
            throw new BusinessException("Please choose a supplier");
        }
        Product product = lockProduct(form.getProductId());
        Supplier supplier = supplierRepository.findById(form.getSupplierId())
                .orElseThrow(() -> new BusinessException("Supplier not found"));

        int quantity = form.getQuantity();
        int before = product.getStockQuantity();

        StockResult result = applyChange(product, StockMovementType.STOCK_IN, quantity,
                form.getUnitCost(), supplier, null, form.getNote(), form.getMovementDate(), username);

        if (form.isUpdateCostPrice()) {
            // Weighted average: (old stock x old cost + new stock x purchase cost) / total stock
            BigDecimal oldValue = product.getCostPrice().multiply(BigDecimal.valueOf(before));
            BigDecimal addedValue = form.getUnitCost().multiply(BigDecimal.valueOf(quantity));
            BigDecimal average = oldValue.add(addedValue)
                    .divide(BigDecimal.valueOf((long) before + quantity), 2, RoundingMode.HALF_UP);
            product.setCostPrice(average);
        }

        auditService.log(username, "STOCK_IN", "Product", product.getId(),
                product.getName() + " +" + quantity + " (" + result.previousQuantity()
                        + " -> " + result.newQuantity() + ") from " + supplier.getName());
        return result;
    }

    // ----------------------------------------------------------- Stock Out

    @Transactional
    public StockResult reduce(StockOutForm form, String username) {
        if (form.getType() == null || !MANUAL_REDUCTIONS.contains(form.getType())) {
            throw new BusinessException("Invalid reason type");
        }
        if (form.getQuantity() == null || form.getQuantity() <= 0) {
            throw new BusinessException("Quantity must be at least 1");
        }
        if (form.getReason() == null || form.getReason().isBlank()) {
            throw new BusinessException("A reason is required");
        }
        Product product = lockProduct(form.getProductId());
        int quantity = form.getQuantity();

        StockResult result = applyChange(product, form.getType(), -quantity,
                null, null, null, form.getReason(), LocalDate.now(), username);

        auditService.log(username, form.getType().name(), "Product", product.getId(),
                product.getName() + " -" + quantity + " (" + result.previousQuantity()
                        + " -> " + result.newQuantity() + ") " + form.getReason());
        return result;
    }

    // ----------------------------------------------------------- Adjustment

    /** Sets the stock to a counted value and records the difference as an ADJUSTMENT. */
    @Transactional
    public StockResult adjust(StockAdjustForm form, String username) {
        if (form.getNewQuantity() == null || form.getNewQuantity() < 0) {
            throw new BusinessException("Counted quantity cannot be negative");
        }
        if (form.getReason() == null || form.getReason().isBlank()) {
            throw new BusinessException("A reason is required");
        }
        Product product = lockProduct(form.getProductId());
        int difference = form.getNewQuantity() - product.getStockQuantity();
        if (difference == 0) {
            throw new BusinessException("The counted quantity equals the current stock. Nothing to adjust.");
        }

        StockResult result = applyChange(product, StockMovementType.ADJUSTMENT, difference,
                null, null, null, form.getReason(), LocalDate.now(), username);

        auditService.log(username, "STOCK_ADJUSTMENT", "Product", product.getId(),
                product.getName() + " (" + result.previousQuantity() + " -> " + result.newQuantity()
                        + ") " + form.getReason());
        return result;
    }

    // -------------------------------------------------------------- Orders

    /**
     * Locks and validates every requested product before an order or its customer is persisted.
     * Product ids are locked in ascending order to keep competing checkouts deadlock-safe.
     */
    @Transactional
    public Map<Long, Product> lockAndValidateNewOrder(Map<Long, Integer> requested) {
        Map<Long, Integer> needed = new TreeMap<>(requested);
        Map<Long, Product> locked = lockProducts(needed);
        List<String> unavailable = new ArrayList<>();
        List<String> shortages = new ArrayList<>();
        needed.forEach((productId, quantity) -> {
            Product product = locked.get(productId);
            if (product.getStatus() != com.example.demo.enums.ProductStatus.ACTIVE) {
                unavailable.add("\"" + product.getName() + "\" is not available for sale");
            } else if (product.getStockQuantity() < quantity) {
                shortages.add(product.getName() + " (available " + product.getStockQuantity()
                        + ", needed " + quantity + ")");
            }
        });
        if (!unavailable.isEmpty()) {
            throw new BusinessException(String.join("; ", unavailable));
        }
        if (!shortages.isEmpty()) {
            throw new BusinessException("Not enough stock: " + String.join("; ", shortages));
        }
        return locked;
    }

    /**
     * Deducts the stock of every item of the order, exactly once.
     * Does nothing when stock was already deducted for this order.
     * If any product is short, nothing is deducted and a BusinessException is thrown.
     * Must be called inside the transaction that changes the order, with the order row locked.
     */
    @Transactional
    public void deductForOrder(Order order, String username) {
        if (order.isStockDeducted()) {
            return;   // already deducted: never deduct twice
        }
        Map<Long, Integer> needed = quantitiesByProduct(order);
        Map<Long, Product> locked = lockProducts(needed);
        validateStock(needed, locked);

        needed.forEach((productId, quantity) -> applyChange(locked.get(productId),
                StockMovementType.ORDER_DEDUCTION, -quantity, null, null, order,
                "Order " + order.getOrderNumber(), LocalDate.now(), username));
        order.setStockDeducted(true);
    }

    /**
     * Returns the stock of every item of the order to the shelf, exactly once.
     * Does nothing when no stock was deducted for this order (or it was already restored).
     */
    @Transactional
    public void restoreForOrder(Order order, String username) {
        if (!order.isStockDeducted()) {
            return;   // nothing to restore
        }
        Map<Long, Integer> returned = quantitiesByProduct(order);
        Map<Long, Product> locked = lockProducts(returned);

        returned.forEach((productId, quantity) -> applyChange(locked.get(productId),
                StockMovementType.ORDER_RESTORE, quantity, null, null, order,
                "Order " + order.getOrderNumber() + " cancelled", LocalDate.now(), username));
        order.setStockDeducted(false);
    }

    // ------------------------------------------------------------ internals

    private Product lockProduct(Long id) {
        if (id == null) {
            throw new BusinessException("Please choose a product");
        }
        return productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BusinessException("Product not found"));
    }

    /** Product ids are always locked in ascending order, so two orders can never deadlock each other. */
    private Map<Long, Product> lockProducts(Map<Long, Integer> sortedQuantities) {
        Map<Long, Product> locked = new LinkedHashMap<>();
        for (Long id : new TreeMap<>(sortedQuantities).keySet()) {
            locked.put(id, lockProduct(id));
        }
        return locked;
    }

    private static void validateStock(Map<Long, Integer> needed, Map<Long, Product> locked) {
        List<String> shortages = new ArrayList<>();
        needed.forEach((productId, quantity) -> {
            Product product = locked.get(productId);
            if (product.getStockQuantity() < quantity) {
                shortages.add(product.getName() + " (available " + product.getStockQuantity()
                        + ", needed " + quantity + ")");
            }
        });
        if (!shortages.isEmpty()) {
            throw new BusinessException("Not enough stock: " + String.join("; ", shortages));
        }
    }

    private static TreeMap<Long, Integer> quantitiesByProduct(Order order) {
        TreeMap<Long, Integer> quantities = new TreeMap<>();
        for (OrderItem item : order.getItems()) {
            quantities.merge(item.getProduct().getId(), item.getQuantity(), Integer::sum);
        }
        return quantities;
    }

    /**
     * The only place where a product's stock changes.
     * delta is positive to add stock and negative to remove it.
     * Must be called inside a transaction, with the product already locked.
     */
    private StockResult applyChange(Product product, StockMovementType type, int delta,
                                    BigDecimal unitCost, Supplier supplier, Order order,
                                    String reason, LocalDate movementDate, String username) {
        if (delta == 0) {
            throw new BusinessException("Quantity must not be zero");
        }
        if ((type == StockMovementType.STOCK_IN || type == StockMovementType.ORDER_RESTORE) && delta < 0) {
            throw new BusinessException("This movement must increase stock");
        }
        if ((MANUAL_REDUCTIONS.contains(type) || type == StockMovementType.ORDER_DEDUCTION) && delta > 0) {
            throw new BusinessException("This movement must reduce stock");
        }
        int before = product.getStockQuantity();
        int after;
        try {
            after = Math.addExact(before, delta);
        } catch (ArithmeticException e) {
            throw new BusinessException("The resulting stock quantity is too large");
        }
        if (after < 0) {
            throw new BusinessException("Not enough stock for \"" + product.getName()
                    + "\". Available: " + before + ", requested: " + (-delta));
        }

        product.setStockQuantity(after);
        productRepository.save(product);

        StockTransaction tx = new StockTransaction();
        tx.setProduct(product);
        tx.setType(type);
        tx.setQuantity(Math.abs(delta));
        tx.setPreviousQuantity(before);
        tx.setNewQuantity(after);
        tx.setUnitCost(unitCost);
        tx.setSupplier(supplier);
        tx.setOrder(order);
        tx.setReason(reason);
        tx.setMovementDate(movementDate);
        tx.setPerformedBy(username);
        stockTransactionRepository.save(tx);

        return new StockResult(product.getName(), before, after, product.getMinStockAlert());
    }
}