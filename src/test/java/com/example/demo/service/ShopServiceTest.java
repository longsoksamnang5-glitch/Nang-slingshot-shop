package com.example.demo.service;

import com.example.demo.Entity.Category;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.ShopProductView;
import com.example.demo.enums.ProductStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ShopServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    private ShopService shopService;

    @BeforeEach
    void setUp() {
        shopService = new ShopService(productRepository, categoryRepository);
    }

    @Test
    void publicSearchUsesActiveProductsAndReturnsDtoWithoutCostPrice() throws Exception {
        Product product = product();
        when(productRepository.searchActiveProducts(
                eq("band"), eq(0L), eq(ProductStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product)));

        Page<ShopProductView> result = shopService.search(" band ", null, "price-low", 0, 12);

        assertEquals(1, result.getTotalElements());
        ShopProductView view = result.getContent().get(0);
        assertEquals("Practice Band", view.name());
        assertEquals(0, new BigDecimal("19.99").compareTo(view.price()));
        assertTrue(view.inStock());
        assertTrue(view.lowStock());

        assertTrue(Arrays.stream(ShopProductView.class.getRecordComponents())
                .anyMatch(component -> component.getName().equals("price")));
        assertFalse(Arrays.stream(ShopProductView.class.getRecordComponents())
                .anyMatch(component -> component.getName().equals("costPrice")));
        verify(productRepository).searchActiveProducts(
                eq("band"), eq(0L), eq(ProductStatus.ACTIVE), any(Pageable.class));
    }

    @Test
    void inactiveProductIsNotReturnedByPublicDetailLookup() {
        when(productRepository.findByIdAndStatus(42L, ProductStatus.ACTIVE))
                .thenReturn(Optional.empty());

        Optional<ShopProductView> result = shopService.findActiveProduct(42L);

        assertTrue(result.isEmpty());
        verify(productRepository).findByIdAndStatus(42L, ProductStatus.ACTIVE);
    }

    private static Product product() {
        Category category = new Category("Rubber Bands");
        category.setId(3L);

        Product product = new Product();
        product.setId(42L);
        product.setName("Practice Band");
        product.setSku("BAND-01");
        product.setCategory(category);
        product.setSellingPrice(new BigDecimal("19.99"));
        product.setCostPrice(new BigDecimal("7.50"));
        product.setStockQuantity(2);
        product.setMinStockAlert(5);
        product.setStatus(ProductStatus.ACTIVE);
        return product;
    }
}
