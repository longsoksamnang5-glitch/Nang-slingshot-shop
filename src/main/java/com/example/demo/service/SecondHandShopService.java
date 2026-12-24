package com.example.demo.service;

import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.dto.SecondHandProductDtos;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ListingType;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;

@Service
public class SecondHandShopService {

    private final ProductListingDetailsRepository listingDetailsRepository;

    public SecondHandShopService(ProductListingDetailsRepository listingDetailsRepository) {
        this.listingDetailsRepository = listingDetailsRepository;
    }

    @Transactional(readOnly = true)
    public Page<SecondHandProductDtos.SecondHandProduct> browse(Long categoryId, ConditionGrade grade,
                                                                BigDecimal minPrice, BigDecimal maxPrice,
                                                                String sort, int page, int size) {
        validate(categoryId, minPrice, maxPrice);
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 50), sort(sort));
        return listingDetailsRepository.searchPublicSecondHand(
                        categoryId == null ? 0L : categoryId, grade, minPrice, maxPrice, pageable)
                .map(SecondHandShopService::toView);
    }

    @Transactional(readOnly = true)
    public SecondHandProductDtos.SecondHandProduct detail(Long productId) {
        ProductListingDetails details = listingDetailsRepository.findPublicSecondHand(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand product not found"));
        return toView(details);
    }

    private static SecondHandProductDtos.SecondHandProduct toView(ProductListingDetails details) {
        Product product = details.getProduct();
        String imageUrl = product.getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed()
                        .thenComparing(ProductImage::getId))
                .map(ProductImage::getImageUrl)
                .findFirst().orElse(null);
        return new SecondHandProductDtos.SecondHandProduct(
                product.getId(), product.getName(), product.getSku(),
                product.getCategory().getId(), product.getCategory().getName(), product.getDescription(),
                product.getSellingPrice(), product.getStockQuantity(), product.getStatus(), imageUrl,
                product.getImages().stream()
                        .sorted(Comparator.comparing(ProductImage::isMainImage).reversed()
                                .thenComparing(ProductImage::getId))
                        .map(ProductImage::getImageUrl)
                        .toList(),
                details.getConditionGrade(), details.getConditionNotes(), details.getKnownDefects(),
                details.getIncludedItems(), details.getYearBought(), details.getOriginalPrice());
    }

    private static Sort sort(String sort) {
        return switch (sort == null ? "newest" : sort.trim().toLowerCase()) {
            case "price-low" -> Sort.by(Sort.Direction.ASC, "product.sellingPrice").and(Sort.by("id"));
            case "price-high" -> Sort.by(Sort.Direction.DESC, "product.sellingPrice").and(Sort.by("id"));
            case "name" -> Sort.by(Sort.Direction.ASC, "product.name").and(Sort.by("id"));
            case "newest" -> Sort.by(Sort.Direction.DESC, "product.createdAt").and(Sort.by("id"));
            default -> throw new BusinessException("Unsupported second-hand sort option");
        };
    }

    private static void validate(Long categoryId, BigDecimal minPrice, BigDecimal maxPrice) {
        if (categoryId != null && categoryId < 1) {
            throw new BusinessException("Category id must be positive");
        }
        if ((minPrice != null && minPrice.signum() < 0)
                || (maxPrice != null && maxPrice.signum() < 0)) {
            throw new BusinessException("Price filters cannot be negative");
        }
        if ((minPrice != null && minPrice.scale() > 2)
                || (maxPrice != null && maxPrice.scale() > 2)) {
            throw new BusinessException("Price filters can have at most two decimal places");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BusinessException("Minimum price cannot exceed maximum price");
        }
    }
}
