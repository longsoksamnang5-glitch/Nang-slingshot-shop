package com.example.demo.Controller;

import com.example.demo.dto.ShopProductView;
import com.example.demo.service.SecondHandShopService;
import com.example.demo.service.ShopService;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class HomeController {

    private static final int PAGE_SIZE = 12;
    private static final int SECOND_HAND_FEATURED_SIZE = 4;

    private final ShopService shopService;
    private final SecondHandShopService secondHandShopService;

    public HomeController(ShopService shopService, SecondHandShopService secondHandShopService) {
        this.shopService = shopService;
        this.secondHandShopService = secondHandShopService;
    }

    @GetMapping({"/", "/home"})
    public String home(Model model) {
        model.addAttribute("categories", shopService.categories());
        var featuredProducts = shopService.featuredProducts();
        model.addAttribute("featuredProducts", featuredProducts);
        model.addAttribute("popularProducts", shopService.popularProducts());
        model.addAttribute("featuredSecondHandProducts", secondHandShopService
                .browse(null, null, null, null, "newest", 0, SECOND_HAND_FEATURED_SIZE)
                .getContent());
        model.addAttribute("heroProduct", featuredProducts.stream()
                .filter(product -> product.imageUrl() != null && !product.imageUrl().isBlank())
                .findFirst()
                .orElse(null));
        return "shop/home";
    }

    @GetMapping("/products")
    public String products(@RequestParam(required = false) String keyword,
                           @RequestParam(required = false) Long categoryId,
                           @RequestParam(defaultValue = "popular") String sort,
                           @RequestParam(defaultValue = "0") int page,
                           Model model) {
        Page<ShopProductView> products = shopService.search(keyword, categoryId, sort, page, PAGE_SIZE);
        model.addAttribute("products", products);
        model.addAttribute("categories", shopService.categories());
        model.addAttribute("keyword", keyword == null ? "" : keyword.trim());
        model.addAttribute("categoryId", categoryId != null && categoryId > 0 ? categoryId : null);
        model.addAttribute("sort", ShopService.normalizeSort(sort));
        return "shop/products";
    }

    @GetMapping("/products/{id}")
    public String productDetail(@PathVariable Long id, Model model) {
        ShopProductView product = shopService.findActiveProduct(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("product", product);
        model.addAttribute("related", shopService.relatedProducts(product.categoryId(), product.id()));
        return "shop/product-detail";
    }

    @GetMapping("/contact")
    public String contact() {
        return "shop/contact";
    }

    @GetMapping("/about")
    public String about() {
        return "about";
    }
}