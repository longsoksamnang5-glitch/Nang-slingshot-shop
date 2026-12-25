package com.example.demo.service;

import com.example.demo.Entity.Category;
import com.example.demo.Entity.Product;
import com.example.demo.Entity.ProductImage;
import com.example.demo.Entity.ProductListingDetails;
import com.example.demo.Repository.ProductListingDetailsRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.ProductForm;
import com.example.demo.dto.SecondHandProductRequest;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecondHandProductServiceTest {

    @Mock
    private ProductService productService;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductListingDetailsRepository listingDetailsRepository;
    @Mock
    private AuditService auditService;
    @Mock
    private FileStorageService fileStorageService;
    @InjectMocks
    private SecondHandProductService secondHandProductService;

    @Test
    void createRequiresAtLeastThreePhotos() {
        assertThrows(BusinessException.class,
                () -> secondHandProductService.create(request(List.of()), photos(2), "admin"));
        verify(productService, never()).create(any(), any(), any());
    }

    @Test
    void createAcceptsThreePhotos() {
        Product product = prepareCreate();

        var created = secondHandProductService.create(request(List.of()), photos(3), "admin");

        assertEquals(3, created.imageUrls().size());
        assertEquals(1, product.getImages().stream().filter(ProductImage::isMainImage).count());
    }

    @Test
    void createAcceptsEightPhotos() {
        prepareCreate();

        var created = secondHandProductService.create(request(List.of()), photos(8), "admin");

        assertEquals(8, created.imageUrls().size());
    }

    @Test
    void createRejectsNinePhotos() {
        assertThrows(BusinessException.class,
                () -> secondHandProductService.create(request(List.of()), photos(9), "admin"));
        verify(productService, never()).create(any(), any(), any());
    }

    @Test
    void createRejectsInvalidCoverSelection() {
        SecondHandProductRequest validFieldsWithInvalidCover = new SecondHandProductRequest(
                request(List.of()).product(), ConditionGrade.GOOD, null, null, null,
                null, null, List.of(), "new-999999999999999999999");

        assertThrows(BusinessException.class,
                () -> secondHandProductService.create(validFieldsWithInvalidCover, photos(3), "admin"));
        verify(fileStorageService, never()).storeSecondHandImage(any());
    }

    @Test
    void updateRequiresAtLeastThreeFinalPhotos() {
        Product product = productWithImages(3);
        ProductListingDetails details = secondHandDetails(product);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(listingDetailsRepository.findByProductId(1L)).thenReturn(Optional.of(details));

        SecondHandProductRequest update = request(List.of(product.getImages().get(0).getId(),
                product.getImages().get(1).getId()));

        assertThrows(BusinessException.class,
                () -> secondHandProductService.update(1L, update, List.of(), "admin"));
        verify(productService, never()).update(any(), any(), any(), any());
    }

    @Test
    void updateAcceptsThreeFinalPhotosWhenEditingLegacyItemWithOnePhoto() {
        Product product = productWithImages(1);
        product.setPinned(true);
        ProductListingDetails details = secondHandDetails(product);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
        when(listingDetailsRepository.findByProductId(1L)).thenReturn(Optional.of(details));
        when(fileStorageService.storeSecondHandImage(any())).thenReturn("/uploads/products/new.jpg");
        AtomicLong ids = new AtomicLong(2);
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.getImages().stream().filter(image -> image.getId() == null)
                    .forEach(image -> image.setId(ids.getAndIncrement()));
            return saved;
        });

        SecondHandProductRequest update = request(
                List.of(product.getImages().get(0).getId()));

        var updated = secondHandProductService.update(1L, update, photos(2), "admin");

        assertEquals(3, updated.imageUrls().size());
        ArgumentCaptor<ProductForm> productForm = ArgumentCaptor.forClass(ProductForm.class);
        verify(productService).update(eq(1L), productForm.capture(), isNull(), eq("admin"));
        assertTrue(productForm.getValue().getPinned());
    }

    private Product prepareCreate() {
        Product product = productWithImages(0);
        when(fileStorageService.storeSecondHandImage(any())).thenReturn("/uploads/products/photo.jpg");
        when(productService.create(any(), isNull(), eq("admin"))).thenReturn(product);
        AtomicLong ids = new AtomicLong(1);
        when(productRepository.saveAndFlush(any(Product.class))).thenAnswer(invocation -> {
            Product saved = invocation.getArgument(0);
            saved.getImages().forEach(image -> image.setId(ids.getAndIncrement()));
            return saved;
        });
        when(listingDetailsRepository.save(any(ProductListingDetails.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        return product;
    }

    private static Product productWithImages(int count) {
        Product product = new Product();
        product.setId(1L);
        product.setName("Used Slingshot");
        product.setSku("USED-1");
        Category category = new Category("Used");
        category.setId(2L);
        product.setCategory(category);
        product.setSellingPrice(BigDecimal.TEN);
        product.setCostPrice(BigDecimal.ONE);
        product.setStatus(ProductStatus.ACTIVE);
        for (int index = 0; index < count; index++) {
            ProductImage image = new ProductImage();
            image.setId((long) index + 1);
            image.setProduct(product);
            image.setImageUrl("/uploads/products/old-" + index + ".jpg");
            image.setMainImage(index == 0);
            product.getImages().add(image);
        }
        return product;
    }

    private static ProductListingDetails secondHandDetails(Product product) {
        ProductListingDetails details = new ProductListingDetails();
        details.setProduct(product);
        details.setListingType(com.example.demo.enums.ListingType.SECOND_HAND);
        details.setConditionGrade(ConditionGrade.GOOD);
        return details;
    }

    private static SecondHandProductRequest request(List<Long> keepImageIds) {
        return new SecondHandProductRequest(
                new SecondHandProductRequest.Product("Used Slingshot", "USED-1", 2L, "Description",
                        BigDecimal.TEN, BigDecimal.ONE, 2, ProductStatus.ACTIVE),
                ConditionGrade.GOOD, null, null, null, null, null, keepImageIds, null);
    }

    private static List<MultipartFile> photos(int count) {
        List<MultipartFile> photos = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            photos.add(new MockMultipartFile("images", "photo-" + index + ".jpg",
                    "image/jpeg", new byte[]{1, 2, 3}));
        }
        return photos;
    }
}
