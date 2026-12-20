package com.example.demo.service;

import com.example.demo.Entity.Category;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.ShopProductView;
import com.example.demo.enums.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

@Service
public class ShopService {

    private static final Set<String> SORT_OPTIONS = Set.of("newest", "name", "price-low", "price-high");

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ShopService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<Category> categories() {
        return categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "name"));
    }

    @Transactional(readOnly = true)
    public List<ShopProductView> featuredProducts() {
        return productRepository.findFeaturedProducts(ProductStatus.ACTIVE,
                        PageRequest.of(0, 8, Sort.by(Sort.Direction.DESC, "createdAt")))
                .stream()
                .map(ShopService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<ShopProductView> search(String keyword, Long categoryId, String sort, int page, int size) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        long normalizedCategoryId = categoryId == null || categoryId < 1 ? 0 : categoryId;
        Pageable pageable = PageRequest.of(Math.max(page, 0), size, sortOrder(sort));
        return productRepository.searchActiveProducts(
                        normalizedKeyword, normalizedCategoryId, ProductStatus.ACTIVE, pageable)
                .map(ShopService::toView);
    }

    @Transactional(readOnly = true)
    public Optional<ShopProductView> findActiveProduct(Long id) {
        return productRepository.findByIdAndStatus(id, ProductStatus.ACTIVE)
                .map(ShopService::toView);
    }

    @Transactional(readOnly = true)
    public List<ShopProductView> relatedProducts(Long categoryId, Long excludedProductId) {
        return productRepository.findRelatedProducts(ProductStatus.ACTIVE, categoryId, excludedProductId,
                        PageRequest.of(0, 4, Sort.by(Sort.Direction.ASC, "name")))
                .stream()
                .map(ShopService::toView)
                .toList();
    }

    public static String normalizeSort(String sort) {
        if (sort == null) {
            return "newest";
        }
        String normalized = sort.trim().toLowerCase(Locale.ROOT);
        return SORT_OPTIONS.contains(normalized) ? normalized : "newest";
    }

    private static Sort sortOrder(String sort) {
        return switch (normalizeSort(sort)) {
            case "name" -> Sort.by(Sort.Direction.ASC, "name").and(Sort.by(Sort.Direction.ASC, "id"));
            case "price-low" -> Sort.by(Sort.Direction.ASC, "sellingPrice").and(Sort.by(Sort.Direction.ASC, "id"));
            case "price-high" -> Sort.by(Sort.Direction.DESC, "sellingPrice").and(Sort.by(Sort.Direction.DESC, "id"));
            default -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
        };
    }

    private static ShopProductView toView(Product product) {
        String imageUrl = product.getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed())
                .map(ProductImage::getImageUrl)
                .findFirst()
                .orElse(null);
        int stock = product.getStockQuantity();
        return new ShopProductView(
                product.getId(), product.getName(), product.getSku(),
                product.getCategory().getId(), product.getCategory().getName(),
                product.getDescription(), product.getSellingPrice(), stock,
                imageUrl, product.isLowStock(), stock > 0);
    }
}
