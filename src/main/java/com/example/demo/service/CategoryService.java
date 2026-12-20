package com.example.demo.service;

import com.example.demo.Entity.Category;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class CategoryService {

    private static final Set<String> PRODUCT_FILTERS = Set.of("HAS_PRODUCTS", "EMPTY");

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final AuditService auditService;

    public CategoryService(CategoryRepository categoryRepository,
                           ProductRepository productRepository,
                           AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<Category> findAll() {
        return categoryRepository.findAll(Sort.by("name"));
    }

    @Transactional(readOnly = true)
    public Page<Category> search(String keyword, String productFilter, int page, int size) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim();
        String normalizedFilter = productFilter != null && PRODUCT_FILTERS.contains(productFilter)
                ? productFilter : "ALL";
        return categoryRepository.search(normalizedKeyword, normalizedFilter,
                PageRequest.of(Math.max(page, 0), size, Sort.by("name")));
    }

    @Transactional(readOnly = true)
    public Category findById(Long id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Category not found"));
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> productCounts() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : productRepository.countProductsPerCategory()) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    @Transactional
    public Category create(Category form, String username) {
        String name = form.getName().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException("A category named \"" + name + "\" already exists");
        }
        Category category = new Category();
        category.setName(name);
        category.setDescription(form.getDescription());
        categoryRepository.save(category);
        auditService.log(username, "CATEGORY_CREATED", "Category", category.getId(), name);
        return category;
    }

    @Transactional
    public Category update(Long id, Category form, String username) {
        Category category = findById(id);
        String name = form.getName().trim();
        if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException("A category named \"" + name + "\" already exists");
        }
        category.setName(name);
        category.setDescription(form.getDescription());
        categoryRepository.save(category);
        auditService.log(username, "CATEGORY_UPDATED", "Category", id, name);
        return category;
    }

    @Transactional
    public void delete(Long id, String username) {
        Category category = findById(id);
        if (productRepository.countByCategoryId(id) > 0) {
            throw new BusinessException("Cannot delete \"" + category.getName()
                    + "\" because it still has products. Move or delete them first.");
        }
        categoryRepository.delete(category);
        auditService.log(username, "CATEGORY_DELETED", "Category", id, category.getName());
    }
}