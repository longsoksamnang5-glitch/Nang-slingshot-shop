package com.example.demo.service;

import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Repository.AuctionRepository;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.AuctionApiDtos;
import com.example.demo.dto.ProductForm;
import com.example.demo.dto.SecondHandProductRequest;
import com.example.demo.enums.AuctionStatus;
import com.example.demo.enums.ListingType;
import com.example.demo.enums.SaleMode;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.AuctionRuleException;
import com.example.demo.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Year;
import java.util.Comparator;
import java.util.EnumSet;

@Service
public class SecondHandProductService {

    private static final EnumSet<AuctionStatus> RUNNING_AUCTION_STATUSES =
            EnumSet.of(AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE);

    private final ProductService productService;
    private final ProductRepository productRepository;
    private final ProductListingDetailsRepository listingDetailsRepository;
    private final AuctionRepository auctionRepository;
    private final AuditService auditService;

    public SecondHandProductService(ProductService productService,
                                    ProductRepository productRepository,
                                    ProductListingDetailsRepository listingDetailsRepository,
                                    AuctionRepository auctionRepository,
                                    AuditService auditService) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.listingDetailsRepository = listingDetailsRepository;
        this.auctionRepository = auctionRepository;
        this.auditService = auditService;
    }

    @Transactional
    public AuctionApiDtos.SecondHandProduct create(SecondHandProductRequest request,
                                                   MultipartFile image, String username) {
        validate(request);
        Product product = productService.create(toProductForm(request), image, username);
        ProductListingDetails details = new ProductListingDetails();
        details.setProduct(product);
        apply(details, request);
        listingDetailsRepository.save(details);
        auditService.log(username, "SECOND_HAND_LISTING_CREATED", "Product", product.getId(),
                "Second-hand details created for " + product.getName());
        return toResponse(product, details);
    }

    @Transactional
    public AuctionApiDtos.SecondHandProduct update(Long productId, SecondHandProductRequest request,
                                                   MultipartFile image, String username) {
        validate(request);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductListingDetails details = listingDetailsRepository.findByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand listing not found"));
        if (details.getListingType() != ListingType.SECOND_HAND) {
            throw new ResourceNotFoundException("Second-hand listing not found");
        }
        if (auctionRepository.existsByProductIdAndStatusIn(productId, RUNNING_AUCTION_STATUSES)
                && request.saleMode() != SaleMode.AUCTION) {
            throw new AuctionRuleException("The sale mode cannot change while the product has a scheduled or active auction");
        }
        productService.update(productId, toProductForm(request), image, username);
        Product updated = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        apply(details, request);
        listingDetailsRepository.save(details);
        auditService.log(username, "SECOND_HAND_LISTING_UPDATED", "Product", productId,
                "Second-hand details updated for " + updated.getName());
        return toResponse(updated, details);
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.SecondHandProduct get(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductListingDetails details = listingDetailsRepository.findByProductId(productId)
                .filter(row -> row.getListingType() == ListingType.SECOND_HAND)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand listing not found"));
        return toResponse(product, details);
    }

    @Transactional(readOnly = true)
    public AuctionApiDtos.SecondHandProductAdmin getAdmin(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductListingDetails details = listingDetailsRepository.findByProductId(productId)
                .filter(row -> row.getListingType() == ListingType.SECOND_HAND)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand listing not found"));
        return new AuctionApiDtos.SecondHandProductAdmin(
                toResponse(product, details), product.getCostPrice(), product.getMinStockAlert());
    }

    @Transactional(readOnly = true)
    public Page<AuctionApiDtos.SecondHandProduct> search(String keyword,
                                                         com.example.demo.enums.ConditionGrade grade,
                                                         int page, int size) {
        return listingDetailsRepository.searchSecondHand(
                        keyword == null ? "" : keyword.trim(), grade != null, grade,
                        ListingType.SECOND_HAND,
                        PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50),
                                Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by("id"))))
                .map(details -> toResponse(details.getProduct(), details));
    }

    private static void validate(SecondHandProductRequest request) {
        if (request.saleMode() == SaleMode.AUCTION
                && request.product().status() != ProductStatus.INACTIVE) {
            throw new AuctionRuleException("Set an auction product to Inactive in the normal shop");
        }
        if (request.yearBought() != null && request.yearBought() > Year.now().getValue()) {
            throw new AuctionRuleException("Year bought cannot be in the future");
        }
    }

    private static ProductForm toProductForm(SecondHandProductRequest request) {
        SecondHandProductRequest.Product source = request.product();
        ProductForm form = new ProductForm();
        form.setName(source.name());
        form.setSku(source.sku());
        form.setCategoryId(source.categoryId());
        form.setDescription(source.description());
        form.setSellingPrice(source.sellingPrice());
        form.setCostPrice(source.costPrice());
        form.setMinStockAlert(source.minStockAlert());
        form.setStatus(request.saleMode() == SaleMode.AUCTION
                ? ProductStatus.INACTIVE : source.status());
        return form;
    }

    private static void apply(ProductListingDetails details, SecondHandProductRequest request) {
        details.setListingType(ListingType.SECOND_HAND);
        details.setSaleMode(request.saleMode());
        details.setConditionGrade(request.conditionGrade());
        details.setConditionNotes(clean(request.conditionNotes()));
        details.setKnownDefects(clean(request.knownDefects()));
        details.setIncludedItems(clean(request.includedItems()));
        details.setYearBought(request.yearBought());
        details.setOriginalPrice(request.originalPrice());
    }

    private static AuctionApiDtos.SecondHandProduct toResponse(Product product,
                                                               ProductListingDetails details) {
        String imageUrl = product.getImages().stream()
                .sorted(Comparator.comparing(com.example.demo.Entity.ProductImage::isMainImage).reversed())
                .map(com.example.demo.Entity.ProductImage::getImageUrl)
                .findFirst().orElse(null);
        return new AuctionApiDtos.SecondHandProduct(
                product.getId(), product.getName(), product.getSku(),
                product.getCategory().getId(), product.getCategory().getName(), product.getDescription(),
                product.getSellingPrice(), product.getStockQuantity(), product.getStatus(), imageUrl,
                product.getImages().stream()
                        .sorted(Comparator.comparing(com.example.demo.Entity.ProductImage::isMainImage).reversed()
                                .thenComparing(com.example.demo.Entity.ProductImage::getId))
                        .map(com.example.demo.Entity.ProductImage::getImageUrl)
                        .toList(),
                details.getConditionGrade(), details.getConditionNotes(), details.getKnownDefects(),
                details.getIncludedItems(), details.getYearBought(), details.getOriginalPrice(),
                details.getSaleMode());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
