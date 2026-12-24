package com.example.demo.Controller;

import com.example.demo.Repository.CategoryRepository;
import com.example.demo.dto.SecondHandProductDtos;
import com.example.demo.enums.ConditionGrade;
import com.example.demo.service.SecondHandShopService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

@Controller
public class SecondHandShopController {

    private static final int PAGE_SIZE = 12;

    private final SecondHandShopService secondHandShopService;
    private final CategoryRepository categoryRepository;

    public SecondHandShopController(SecondHandShopService secondHandShopService,
                                    CategoryRepository categoryRepository) {
        this.secondHandShopService = secondHandShopService;
        this.categoryRepository = categoryRepository;
    }

    @GetMapping("/second-hand")
    public String list(@RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) ConditionGrade grade,
                       @RequestParam(required = false) BigDecimal minPrice,
                       @RequestParam(required = false) BigDecimal maxPrice,
                       @RequestParam(defaultValue = "newest") String sort,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        Page<SecondHandProductDtos.SecondHandProduct> products =
                secondHandShopService.browse(categoryId, grade, minPrice, maxPrice, sort, page, PAGE_SIZE);
        model.addAttribute("products", products);
        model.addAttribute("categories", categoryRepository.findAll(Sort.by("name")));
        model.addAttribute("grades", ConditionGrade.values());
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("grade", grade);
        model.addAttribute("minPrice", minPrice);
        model.addAttribute("maxPrice", maxPrice);
        model.addAttribute("sort", sort);
        return "shop/second-hand";
    }

    @GetMapping("/second-hand/{productId}")
    public String detail(@PathVariable Long productId, Model model) {
        SecondHandProductDtos.SecondHandProduct product = secondHandShopService.detail(productId);
        model.addAttribute("product", product);
        model.addAttribute("gradeDescription", gradeDescription(product.conditionGrade()));
        return "shop/second-hand-detail";
    }

    private static String gradeDescription(ConditionGrade grade) {
        if (grade == null) {
            return "Condition details are provided by the shop.";
        }
        return switch (grade) {
            case LIKE_NEW -> "Very lightly used and in excellent condition.";
            case GOOD -> "Used, well cared for, and fully usable.";
            case FAIR -> "Visible wear from use; review the condition notes.";
            case FOR_PARTS -> "Sold for parts or repair; review known defects carefully.";
        };
    }
}
