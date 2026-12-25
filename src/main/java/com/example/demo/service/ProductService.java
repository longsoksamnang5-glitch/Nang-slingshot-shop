package com.example.demo.service;

import com.example.demo.Repository.CategoryRepository;
import com.example.demo.dto.ProductForm;
import com.example.demo.dto.ProductListItem;
import com.example.demo.Entity.Category;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.OrderItemRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.Repository.StockTransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class ProductService {

    private static final Set<String> STOCK_FILTERS = Set.of("OUT", "LOW", "IN");

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OrderItemRepository orderItemRepository;
    private final StockTransactionRepository stockTransactionRepository;
    private final FileStorageService fileStorageService;
    private final AuditService auditService;

    public ProductService(ProductRepository productRepository,
                          CategoryRepository categoryRepository,
                          OrderItemRepository orderItemRepository,
                          StockTransactionRepository stockTransactionRepository,
                          FileStorageService fileStorageService,
                          AuditService auditService) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.orderItemRepository = orderItemRepository;
        this.stockTransactionRepository = stockTransactionRepository;
        this.fileStorageService = fileStorageService;
        this.auditService = auditService;
    }

    // ---------------------------------------------------------------- read

    @Transactional(readOnly = true)
    public Page<ProductListItem> search(String keyword, Long categoryId, ProductStatus status,
                                        String stock, int page, int size) {
        String kw = keyword == null ? "" : keyword.trim();
        long catId = categoryId == null ? 0L : categoryId;
        boolean filterStatus = status != null;
        ProductStatus statusValue = filterStatus ? status : ProductStatus.ACTIVE;
        String stockFilter = (stock != null && STOCK_FILTERS.contains(stock)) ? stock : "";

        Pageable pageable = PageRequest.of(Math.max(page, 0), size, Sort.by(Sort.Direction.DESC, "id"));
        return productRepository.search(kw, catId, filterStatus, statusValue, stockFilter, pageable)
                .map(this::toListItem);
    }

    @Transactional(readOnly = true)
    public ProductForm getForm(Long id) {
        return toForm(getProduct(id));
    }

    /** Refills the display-only fields when the edit form is shown again after an error. */
    @Transactional(readOnly = true)
    public void populateReadOnlyFields(Long id, ProductForm form) {
        Product product = getProduct(id);
        form.setCurrentImageUrl(mainImageUrl(product));
        form.setCurrentStock(product.getStockQuantity());
    }

    // --------------------------------------------------------------- write

    @Transactional
    public Product create(ProductForm form, MultipartFile image, String username) {
        String sku = normalizeSku(form.getSku());
        if (productRepository.existsBySku(sku)) {
            throw new BusinessException("SKU \"" + sku + "\" is already used by another product");
        }
        Category category = getCategory(form.getCategoryId());

        Product product = new Product();
        apply(product, form, category, sku);
        product.setStockQuantity(0);   // stock only changes through Stock In / Stock Out / orders

        String imageUrl = null;
        if (image != null && !image.isEmpty()) {
            imageUrl = fileStorageService.storeProductImage(image);
            addImage(product, imageUrl);
        }
        try {
            productRepository.saveAndFlush(product);
        } catch (RuntimeException e) {
            fileStorageService.delete(imageUrl);
            throw e;
        }
        auditService.log(username, "PRODUCT_CREATED", "Product", product.getId(),
                "SKU " + sku + " - " + product.getName());
        return product;
    }

    @Transactional
    public void update(Long id, ProductForm form, MultipartFile image, String username) {
        Product product = getProduct(id);
        String sku = normalizeSku(form.getSku());
        if (productRepository.existsBySkuAndIdNot(sku, id)) {
            throw new BusinessException("SKU \"" + sku + "\" is already used by another product");
        }
        Category category = getCategory(form.getCategoryId());
        apply(product, form, category, sku);

        String newUrl = null;
        List<String> oldUrls = List.of();
        if (image != null && !image.isEmpty()) {
            newUrl = fileStorageService.storeProductImage(image);
            oldUrls = product.getImages().stream().map(ProductImage::getImageUrl).toList();
            product.getImages().clear();
            addImage(product, newUrl);
        }
        try {
            productRepository.saveAndFlush(product);
        } catch (RuntimeException e) {
            fileStorageService.delete(newUrl);
            throw e;
        }
        oldUrls.forEach(fileStorageService::delete);
        auditService.log(username, "PRODUCT_UPDATED", "Product", id, "SKU " + sku + " - " + product.getName());
    }

    @Transactional
    public boolean delete(Long id, String username) {
        Product product = getProduct(id);
        boolean hasOrderHistory = orderItemRepository.existsByProductId(id);
        boolean hasStockHistory = stockTransactionRepository.existsByProductId(id);
        if (hasOrderHistory || hasStockHistory) {
            product.setStatus(ProductStatus.INACTIVE);
            productRepository.save(product);
            auditService.log(username, "PRODUCT_DEACTIVATED", "Product", id,
                    "SKU " + product.getSku() + " - " + product.getName()
                            + " (has order or stock history)");
            return false;
        }
        List<String> urls = product.getImages().stream().map(ProductImage::getImageUrl).toList();
        productRepository.delete(product);
        productRepository.flush();
        urls.forEach(fileStorageService::delete);
        auditService.log(username, "PRODUCT_DELETED", "Product", id,
                "SKU " + product.getSku() + " - " + product.getName());
        return true;
    }

    // ------------------------------------------------------------- helpers

    private Product getProduct(Long id) {
        return productRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Product not found"));
    }

    private Category getCategory(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Category not found"));
    }

    private static String normalizeSku(String sku) {
        return sku.trim().toUpperCase(Locale.ROOT);
    }

    private static void apply(Product p, ProductForm f, Category category, String sku) {
        p.setName(f.getName());
        p.setSku(sku);
        p.setCategory(category);
        p.setDescription(f.getDescription());
        p.setSellingPrice(f.getSellingPrice());
        p.setCostPrice(f.getCostPrice());
        p.setMinStockAlert(f.getMinStockAlert());
        p.setStatus(f.getStatus());
        if (f.getPinned() != null) {
            p.setPinned(f.getPinned());
        }
    }

    private static void addImage(Product product, String url) {
        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setImageUrl(url);
        image.setMainImage(true);
        product.getImages().add(image);
    }

    private static String mainImageUrl(Product p) {
        return p.getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed())
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);
    }

    private ProductListItem toListItem(Product p) {
        return new ProductListItem(
                p.getId(), p.getName(), p.getSku(), p.getCategory().getName(),
                p.getSellingPrice(), p.getCostPrice(), p.getStockQuantity(), p.getMinStockAlert(),
                p.getStatus(), mainImageUrl(p), p.isLowStock(), p.isOutOfStock(), p.isPinned());
    }

    private ProductForm toForm(Product p) {
        ProductForm f = new ProductForm();
        f.setName(p.getName());
        f.setSku(p.getSku());
        f.setCategoryId(p.getCategory().getId());
        f.setDescription(p.getDescription());
        f.setSellingPrice(p.getSellingPrice());
        f.setCostPrice(p.getCostPrice());
        f.setMinStockAlert(p.getMinStockAlert());
        f.setStatus(p.getStatus());
        f.setPinned(p.isPinned());
        f.setCurrentImageUrl(mainImageUrl(p));
        f.setCurrentStock(p.getStockQuantity());
        return f;
    }
}