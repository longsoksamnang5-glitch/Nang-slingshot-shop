package com.example.demo.service;

import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.dto.RankedShopProductRow;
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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
        shopService = new ShopService(productRepository, categoryRepository,
                Clock.fixed(Instant.parse("2026-12-25T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void publicSearchDefaultsToPopularityAndPreservesFiltersAndPagination() {
        RankedShopProductRow product = rankedProduct();
        Pageable requestedPage = Pageable.ofSize(12).withPage(2);
        when(productRepository.searchRankedActiveProducts(
                eq("band"), eq(3L), any(LocalDateTime.class), eq("popular"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(product), requestedPage, 25));

        Page<ShopProductView> result = shopService.search(" band ", 3L, null, 2, 12);

        assertEquals(25, result.getTotalElements());
        assertEquals(2, result.getNumber());
        ShopProductView view = result.getContent().get(0);
        assertEquals("Practice Band", view.name());
        assertEquals(0, new BigDecimal("19.99").compareTo(view.price()));
        assertTrue(view.inStock());
        assertTrue(view.lowStock());
        assertEquals(7, view.popularUnits());
        assertEquals(20, view.allTimeUnits());
        assertTrue(view.pinned());
        verify(productRepository).searchRankedActiveProducts(
                eq("band"), eq(3L), eq(LocalDateTime.of(2026, 11, 25, 0, 0)),
                eq("popular"), eq(requestedPage));
    }

    @Test
    void alternateSortOptionsArePreserved() {
        when(productRepository.searchRankedActiveProducts(
                eq(""), eq(0L), any(LocalDateTime.class), eq("price-low"), any(Pageable.class)))
                .thenReturn(Page.empty());

        shopService.search(null, null, "price-low", 0, 12);

        verify(productRepository).searchRankedActiveProducts(
                eq(""), eq(0L), any(LocalDateTime.class), eq("price-low"), any(Pageable.class));
        assertEquals("popular", ShopService.normalizeSort(null));
        assertEquals("popular", ShopService.normalizeSort("not-a-sort"));
        assertEquals("newest", ShopService.normalizeSort(" NEWEST "));
    }

    @Test
    void inactiveProductIsNotReturnedByPublicDetailLookup() {
        when(productRepository.findByIdAndStatus(42L, ProductStatus.ACTIVE))
                .thenReturn(Optional.empty());

        Optional<ShopProductView> result = shopService.findActiveProduct(42L);

        assertTrue(result.isEmpty());
        verify(productRepository).findByIdAndStatus(42L, ProductStatus.ACTIVE);
    }

    private static RankedShopProductRow rankedProduct() {
        RankedShopProductRow product = mock(RankedShopProductRow.class);
        when(product.getId()).thenReturn(42L);
        when(product.getName()).thenReturn("Practice Band");
        when(product.getSku()).thenReturn("BAND-01");
        when(product.getCategoryId()).thenReturn(3L);
        when(product.getCategoryName()).thenReturn("Rubber Bands");
        when(product.getDescription()).thenReturn("Elastic band");
        when(product.getPrice()).thenReturn(new BigDecimal("19.99"));
        when(product.getStock()).thenReturn(2);
        when(product.getMinStockAlert()).thenReturn(5);
        when(product.getImageUrl()).thenReturn("/images/band.jpg");
        when(product.getPopularUnits()).thenReturn(7L);
        when(product.getAllTimeUnits()).thenReturn(20L);
        when(product.getPinned()).thenReturn(true);
        return product;
    }
}
