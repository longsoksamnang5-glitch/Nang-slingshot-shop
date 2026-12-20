package com.example.demo.Controller;

import com.example.demo.enums.StockMovementType;
import com.example.demo.service.InventoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AdminInventoryController {

    private static final int PAGE_SIZE = 15;

    private final InventoryService inventoryService;

    public AdminInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/admin/inventory")
    public String index(@RequestParam(required = false) Long productId,
                        @RequestParam(required = false) StockMovementType type,
                        @RequestParam(defaultValue = "0") int page,
                        Model model) {
        model.addAttribute("summary", inventoryService.getSummary());
        model.addAttribute("lowStock", inventoryService.lowStockProducts());
        model.addAttribute("outOfStock", inventoryService.outOfStockProducts());
        model.addAttribute("history", inventoryService.getHistory(productId, type, page, PAGE_SIZE));
        model.addAttribute("products", inventoryService.productOptions());
        model.addAttribute("types", StockMovementType.values());
        model.addAttribute("productId", productId);
        model.addAttribute("type", type);
        return "admin/inventory/index";
    }
}