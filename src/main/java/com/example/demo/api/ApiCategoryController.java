package com.example.demo.api;

import com.example.demo.dto.ApiCategoryRequest;
import com.example.demo.dto.ApiCategoryResponse;
import com.example.demo.Entity.Category;
import com.example.demo.exception.BusinessException;
import com.example.demo.exception.ConflictException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/categories")
public class ApiCategoryController {

    private final CategoryService categoryService;

    public ApiCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public List<ApiCategoryResponse> list() {
        return categoryService.findAll().stream().map(this::toResponse).toList();
    }

    @GetMapping("/{id}")
    public ApiCategoryResponse get(@PathVariable Long id) {
        try {
            return toResponse(categoryService.findById(id));
        } catch (BusinessException ex) {
            throw new ResourceNotFoundException("Category not found");
        }
    }

    @PostMapping
    public ResponseEntity<ApiCategoryResponse> create(
            @Valid @RequestBody ApiCategoryRequest request, Principal principal) {
        Category category = new Category();
        category.setName(request.getName());
        category.setDescription(request.getDescription());
        Category saved = categoryService.create(category, principal.getName());
        return ResponseEntity.created(URI.create("/api/categories/" + saved.getId()))
                .body(toResponse(saved));
    }

    @PutMapping("/{id}")
    public ApiCategoryResponse update(@PathVariable Long id,
                                      @Valid @RequestBody ApiCategoryRequest request,
                                      Principal principal) {
        Category category = new Category();
        category.setName(request.getName());
        category.setDescription(request.getDescription());
        try {
            return toResponse(categoryService.update(id, category, principal.getName()));
        } catch (BusinessException ex) {
            if (ex.getMessage().startsWith("A category named")) {
                throw ex;
            }
            throw new ResourceNotFoundException("Category not found");
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, Principal principal) {
        try {
            categoryService.delete(id, principal.getName());
        } catch (BusinessException ex) {
            if (ex.getMessage().startsWith("Cannot delete")) {
                throw new ConflictException(ex.getMessage());
            }
            throw new ResourceNotFoundException("Category not found");
        }
        return ResponseEntity.noContent().build();
    }

    private ApiCategoryResponse toResponse(Category category) {
        return new ApiCategoryResponse(category.getId(), category.getName(), category.getDescription());
    }
}
