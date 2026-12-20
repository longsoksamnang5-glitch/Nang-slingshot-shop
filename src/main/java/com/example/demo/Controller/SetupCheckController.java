package com.example.demo.Controller;

import com.example.demo.Repository.CategoryRepository;
import com.example.demo.Repository.ProductRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SetupCheckController {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public SetupCheckController(CategoryRepository categoryRepository,
                                ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @GetMapping("/setup-check")
    public String check() {
        return "Connected to demo_db. Categories: " + categoryRepository.count()
                + ", Products: " + productRepository.count();
    }
}