package com.example.demo.service;

import com.example.demo.Entity.Category;
import com.example.demo.Entity.Product;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.OrderItemRepository;
import com.example.demo.Repository.ProductRepository;
import com.example.demo.Repository.StockTransactionRepository;
import com.example.demo.dto.ProductForm;
import com.example.demo.enums.ProductStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private OrderItemRepository orderItemRepository;

    @Mock
    private StockTransactionRepository stockTransactionRepository;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private ProductService productService;

    @Test
    void newProductUsesUppercaseSkuAndStartsWithZeroStock() {
        Category category = new Category("Slingshots");
        category.setId(1L);
        when(productRepository.existsBySku("NANG-01")).thenReturn(false);
        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(productRepository.saveAndFlush(any(Product.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Product saved = productService.create(productForm(" nang-01 "), null, "admin");

        assertEquals("NANG-01", saved.getSku());
        assertEquals(0, saved.getStockQuantity());
        assertEquals(category, saved.getCategory());
        verify(productRepository).saveAndFlush(saved);
    }

    @Test
    void productWithStockHistoryIsDeactivatedInsteadOfDeleted() {
        Product product = new Product();
        product.setId(9L);
        product.setName("Practice Slingshot");
        product.setSku("PRACTICE-01");
        product.setStatus(ProductStatus.ACTIVE);
        when(productRepository.findById(9L)).thenReturn(Optional.of(product));
        when(orderItemRepository.existsByProductId(9L)).thenReturn(false);
        when(stockTransactionRepository.existsByProductId(9L)).thenReturn(true);

        boolean deleted = productService.delete(9L, "admin");

        assertFalse(deleted);
        assertEquals(ProductStatus.INACTIVE, product.getStatus());
        verify(productRepository).save(product);
        verify(productRepository, never()).delete(any(Product.class));
    }

    @Test
    void productWithOrderHistoryIsDeactivatedInsteadOfDeleted() {
        Product product = new Product();
        product.setId(10L);
        product.setName("Competition Slingshot");
        product.setSku("COMP-01");
        product.setStatus(ProductStatus.ACTIVE);
        when(productRepository.findById(10L)).thenReturn(Optional.of(product));
        when(orderItemRepository.existsByProductId(10L)).thenReturn(true);

        boolean deleted = productService.delete(10L, "admin");

        assertFalse(deleted);
        assertEquals(ProductStatus.INACTIVE, product.getStatus());
        verify(productRepository).save(product);
        verify(productRepository, never()).delete(any(Product.class));
    }

    private static ProductForm productForm(String sku) {
        ProductForm form = new ProductForm();
        form.setName("Practice Slingshot");
        form.setSku(sku);
        form.setCategoryId(1L);
        form.setSellingPrice(new BigDecimal("20.00"));
        form.setCostPrice(new BigDecimal("10.00"));
        form.setMinStockAlert(5);
        form.setStatus(ProductStatus.ACTIVE);
        return form;
    }
}
