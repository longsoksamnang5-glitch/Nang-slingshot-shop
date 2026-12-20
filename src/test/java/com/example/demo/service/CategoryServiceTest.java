package com.example.demo.service;

import com.example.demo.Entity.Category;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private CategoryService categoryService;

    @Test
    void categorySearchTrimsKeywordNormalizesFilterAndClampsPage() {
        when(categoryRepository.search("slingshot", "ALL",
                PageRequest.of(0, 10, Sort.by("name"))))
                .thenReturn(new PageImpl<>(List.of(new Category("Slingshots"))));

        assertTrue(categoryService.search(" slingshot ", "invalid", -1, 10).hasContent());

        verify(categoryRepository).search("slingshot", "ALL",
                PageRequest.of(0, 10, Sort.by("name")));
    }
}
