package com.example.demo.service;

import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.SecondHandPhotoView;
import com.example.demo.dto.SecondHandProductDtos;
import com.example.demo.dto.ProductForm;
import com.example.demo.dto.SecondHandProductRequest;
import com.example.demo.enums.ListingType;
import com.example.demo.enums.SaleMode;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Year;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class SecondHandProductService {

    private final ProductService productService;
    private final ProductRepository productRepository;
    private final ProductListingDetailsRepository listingDetailsRepository;
    private final AuditService auditService;
    private final FileStorageService fileStorageService;

    public SecondHandProductService(ProductService productService,
                                    ProductRepository productRepository,
                                    ProductListingDetailsRepository listingDetailsRepository,
                                    AuditService auditService,
                                    FileStorageService fileStorageService) {
        this.productService = productService;
        this.productRepository = productRepository;
        this.listingDetailsRepository = listingDetailsRepository;
        this.auditService = auditService;
        this.fileStorageService = fileStorageService;
    }

    @Transactional
    public SecondHandProductDtos.SecondHandProduct create(SecondHandProductRequest request,
                                                          List<MultipartFile> images, String username) {
        validate(request);
        List<MultipartFile> uploads = acceptedUploads(images);
        validatePhotoCount(0, uploads);
        String coverPhoto = resolveCover(request.coverPhoto(), List.of(), uploads.size());
        List<String> storedUrls = storeAll(uploads);
        try {
            Product product = productService.create(toProductForm(request), null, username);
            appendImages(product, storedUrls, coverPhoto);
            productRepository.saveAndFlush(product);

            ProductListingDetails details = new ProductListingDetails();
            details.setProduct(product);
            details.setSaleMode(SaleMode.FIXED_PRICE);
            apply(details, request);
            listingDetailsRepository.save(details);
            auditService.log(username, "SECOND_HAND_LISTING_CREATED", "Product", product.getId(),
                    "Second-hand details created for " + product.getName());
            return toResponse(product, details);
        } catch (RuntimeException e) {
            storedUrls.forEach(fileStorageService::delete);
            throw e;
        }
    }

    @Transactional
    public SecondHandProductDtos.SecondHandProduct update(Long productId, SecondHandProductRequest request,
                                                          List<MultipartFile> images, String username) {
        validate(request);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductListingDetails details = listingDetailsRepository.findByProductId(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand listing not found"));
        if (details.getListingType() != ListingType.SECOND_HAND) {
            throw new ResourceNotFoundException("Second-hand listing not found");
        }
        List<MultipartFile> uploads = acceptedUploads(images);
        Set<Long> retainedIds = retainedImageIds(request.keepImageIds(), product.getImages());
        validatePhotoCount(retainedIds.size(), uploads);
        List<ProductImage> retainedImages = product.getImages().stream()
                .filter(image -> retainedIds.contains(image.getId()))
                .toList();
        String coverPhoto = resolveCover(request.coverPhoto(), retainedImages, uploads.size());
        List<String> storedUrls = storeAll(uploads);
        List<String> removedUrls = new ArrayList<>();
        try {
            ProductForm productForm = toProductForm(request);
            productForm.setPinned(product.isPinned());
            productService.update(productId, productForm, null, username);
            product.getImages().removeIf(image -> {
                if (retainedIds.contains(image.getId())) {
                    return false;
                }
                removedUrls.add(image.getImageUrl());
                return true;
            });
            appendImages(product, storedUrls, coverPhoto);
            productRepository.saveAndFlush(product);

            apply(details, request);
            listingDetailsRepository.save(details);
            auditService.log(username, "SECOND_HAND_LISTING_UPDATED", "Product", productId,
                    "Second-hand details updated for " + product.getName());
            deleteAfterCommit(removedUrls);
            return toResponse(product, details);
        } catch (RuntimeException e) {
            storedUrls.forEach(fileStorageService::delete);
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public SecondHandProductDtos.SecondHandProduct get(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductListingDetails details = listingDetailsRepository.findByProductId(productId)
                .filter(row -> row.getListingType() == ListingType.SECOND_HAND)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand listing not found"));
        return toResponse(product, details);
    }

    @Transactional(readOnly = true)
    public SecondHandProductDtos.SecondHandProductAdmin getAdmin(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        ProductListingDetails details = listingDetailsRepository.findByProductId(productId)
                .filter(row -> row.getListingType() == ListingType.SECOND_HAND)
                .orElseThrow(() -> new ResourceNotFoundException("Second-hand listing not found"));
        return new SecondHandProductDtos.SecondHandProductAdmin(
                toResponse(product, details), product.getCostPrice(), product.getMinStockAlert());
    }

    @Transactional(readOnly = true)
    public List<SecondHandPhotoView> getPhotos(Long productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Product not found"));
        return product.getImages().stream()
                .sorted(Comparator.comparing(ProductImage::isMainImage).reversed()
                        .thenComparing(ProductImage::getId))
                .map(image -> new SecondHandPhotoView(image.getId(), image.getImageUrl(), image.isMainImage()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<SecondHandProductDtos.SecondHandProduct> search(String keyword,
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
        if (request.yearBought() != null && request.yearBought() > Year.now().getValue()) {
            throw new BusinessException("Year bought cannot be in the future");
        }
    }

    private static List<MultipartFile> acceptedUploads(List<MultipartFile> images) {
        if (images == null) {
            return List.of();
        }
        List<MultipartFile> uploads = images.stream()
                .filter(image -> image != null && !image.isEmpty())
                .toList();
        if (uploads.size() > 8) {
            throw new BusinessException("A second-hand item can have no more than 8 photos");
        }
        if (uploads.stream().anyMatch(image -> image.getSize() > 5L * 1024 * 1024)) {
            throw new BusinessException("Each photo must be 5 MB or smaller");
        }
        return uploads;
    }

    private static Set<Long> retainedImageIds(List<Long> requestedIds, List<ProductImage> currentImages) {
        List<Long> ids = requestedIds == null ? List.of() : requestedIds;
        Set<Long> retained = new HashSet<>(ids);
        if (retained.size() != ids.size() || retained.contains(null)) {
            throw new BusinessException("The selected photos are invalid");
        }
        Set<Long> current = currentImages.stream().map(ProductImage::getId).collect(Collectors.toSet());
        if (!current.containsAll(retained)) {
            throw new BusinessException("The selected photos do not belong to this item");
        }
        return retained;
    }

    private static void validatePhotoCount(int retainedCount, List<MultipartFile> uploads) {
        int total = retainedCount + uploads.size();
        if (total < 3) {
            throw new BusinessException("Add or keep at least 3 photos for this second-hand item");
        }
        if (total > 8) {
            throw new BusinessException("A second-hand item can have no more than 8 photos");
        }
    }

    private static String resolveCover(String requestedCover, List<ProductImage> retained, int uploadCount) {
        String cover = requestedCover;
        if (cover == null || cover.isBlank()) {
            if (!retained.isEmpty()) {
                ProductImage currentCover = retained.stream()
                        .filter(ProductImage::isMainImage)
                        .findFirst()
                        .orElse(retained.get(0));
                cover = "existing-" + currentCover.getId();
            } else if (uploadCount > 0) {
                cover = "new-0";
            }
        }
        String selectedCover = cover;
        boolean matchesExisting = retained.stream()
                .anyMatch(image -> selectedCover.equals("existing-" + image.getId()));
        boolean matchesNew = selectedCover != null && selectedCover.matches("new-[0-7]")
                && Integer.parseInt(selectedCover.substring("new-".length())) < uploadCount;
        if (!matchesExisting && !matchesNew) {
            throw new BusinessException("Choose one of the retained or uploaded photos as the cover");
        }
        return selectedCover;
    }

    private List<String> storeAll(List<MultipartFile> uploads) {
        List<String> urls = new ArrayList<>();
        try {
            for (MultipartFile upload : uploads) {
                urls.add(fileStorageService.storeSecondHandImage(upload));
            }
            return urls;
        } catch (RuntimeException e) {
            urls.forEach(fileStorageService::delete);
            throw e;
        }
    }

    private static void appendImages(Product product, List<String> urls, String coverPhoto) {
        for (ProductImage image : product.getImages()) {
            image.setMainImage(coverPhoto.equals("existing-" + image.getId()));
        }
        for (int index = 0; index < urls.size(); index++) {
            ProductImage image = new ProductImage();
            image.setProduct(product);
            image.setImageUrl(urls.get(index));
            image.setMainImage(coverPhoto.equals("new-" + index));
            product.getImages().add(image);
        }
    }

    private void deleteAfterCommit(List<String> imageUrls) {
        if (imageUrls.isEmpty()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                imageUrls.forEach(fileStorageService::delete);
            }
        });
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
        form.setStatus(source.status());
        return form;
    }

    private static void apply(ProductListingDetails details, SecondHandProductRequest request) {
        details.setListingType(ListingType.SECOND_HAND);
        details.setConditionGrade(request.conditionGrade());
        details.setConditionNotes(clean(request.conditionNotes()));
        details.setKnownDefects(clean(request.knownDefects()));
        details.setIncludedItems(clean(request.includedItems()));
        details.setYearBought(request.yearBought());
        details.setOriginalPrice(request.originalPrice());
    }

    private static SecondHandProductDtos.SecondHandProduct toResponse(Product product,
                                                                      ProductListingDetails details) {
        String imageUrl = product.getImages().stream()
                .sorted(Comparator.comparing(com.example.demo.Entity.ProductImage::isMainImage).reversed())
                .map(com.example.demo.Entity.ProductImage::getImageUrl)
                .findFirst().orElse(null);
        return new SecondHandProductDtos.SecondHandProduct(
                product.getId(), product.getName(), product.getSku(),
                product.getCategory().getId(), product.getCategory().getName(), product.getDescription(),
                product.getSellingPrice(), product.getStockQuantity(), product.getStatus(), imageUrl,
                product.getImages().stream()
                        .sorted(Comparator.comparing(com.example.demo.Entity.ProductImage::isMainImage).reversed()
                                .thenComparing(com.example.demo.Entity.ProductImage::getId))
                        .map(com.example.demo.Entity.ProductImage::getImageUrl)
                        .toList(),
                details.getConditionGrade(), details.getConditionNotes(), details.getKnownDefects(),
                details.getIncludedItems(), details.getYearBought(), details.getOriginalPrice());
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
