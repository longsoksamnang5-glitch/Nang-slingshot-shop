package com.example.demo.Controller;

import com.example.demo.dto.StockAdjustForm;
import com.example.demo.dto.StockInForm;
import com.example.demo.dto.StockOutForm;
import com.example.demo.dto.StockResult;
import com.example.demo.enums.StockMovementType;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.InventoryService;
import com.example.demo.service.StockService;
import com.example.demo.service.SupplierService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/admin")
public class AdminStockController {

    private static final String BUSY_MESSAGE = "The stock was changed by someone else at the same time. Please try again.";

    private final StockService stockService;
    private final InventoryService inventoryService;
    private final SupplierService supplierService;

    public AdminStockController(StockService stockService,
                                InventoryService inventoryService,
                                SupplierService supplierService) {
        this.stockService = stockService;
        this.inventoryService = inventoryService;
        this.supplierService = supplierService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    // ------------------------------------------------------------- Stock In

    @GetMapping("/stock-in")
    public String stockInPage(@RequestParam(required = false) Long productId, Model model) {
        StockInForm form = new StockInForm();
        form.setProductId(productId);
        form.setMovementDate(LocalDate.now());
        model.addAttribute("form", form);
        return stockInView(model);
    }

    @PostMapping("/stock-in")
    public String stockIn(@Valid @ModelAttribute("form") StockInForm form, BindingResult result,
                          Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                StockResult r = stockService.stockIn(form, principal.getName());
                flashResult(ra, "Stock added", r);
                return "redirect:/admin/inventory";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            } catch (ConcurrencyFailureException e) {
                result.reject("business", BUSY_MESSAGE);
            }
        }
        return stockInView(model);
    }

    // ------------------------------------------------------------ Stock Out

    @GetMapping("/stock-out")
    public String stockOutPage(@RequestParam(required = false) Long productId, Model model) {
        StockOutForm form = new StockOutForm();
        form.setProductId(productId);
        model.addAttribute("outForm", form);
        return stockOutView(model);
    }

    @PostMapping("/stock-out")
    public String reduce(@Valid @ModelAttribute("outForm") StockOutForm form, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                StockResult r = stockService.reduce(form, principal.getName());
                flashResult(ra, "Stock reduced", r);
                return "redirect:/admin/inventory";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            } catch (ConcurrencyFailureException e) {
                result.reject("business", BUSY_MESSAGE);
            }
        }
        return stockOutView(model);
    }

    @PostMapping("/stock-adjust")
    public String adjust(@Valid @ModelAttribute("adjustForm") StockAdjustForm form, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                StockResult r = stockService.adjust(form, principal.getName());
                flashResult(ra, "Stock corrected", r);
                return "redirect:/admin/inventory";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            } catch (ConcurrencyFailureException e) {
                result.reject("business", BUSY_MESSAGE);
            }
        }
        return stockOutView(model);
    }

    // -------------------------------------------------------------- helpers

    private String stockInView(Model model) {
        model.addAttribute("products", inventoryService.productOptions());
        model.addAttribute("suppliers", supplierService.findAll());
        return "admin/stock/stock-in";
    }

    private String stockOutView(Model model) {
        if (!model.containsAttribute("outForm")) {
            model.addAttribute("outForm", new StockOutForm());
        }
        if (!model.containsAttribute("adjustForm")) {
            model.addAttribute("adjustForm", new StockAdjustForm());
        }
        Map<StockMovementType, String> reduceTypes = new LinkedHashMap<>();
        reduceTypes.put(StockMovementType.DAMAGED, "Damaged");
        reduceTypes.put(StockMovementType.LOST, "Lost");
        reduceTypes.put(StockMovementType.STOCK_OUT, "Other / manual stock out");
        model.addAttribute("reduceTypes", reduceTypes);
        model.addAttribute("products", inventoryService.productOptions());
        return "admin/stock/stock-out";
    }

    /** Success toast, plus a warning toast when the product is now low or out of stock. */
    private void flashResult(RedirectAttributes ra, String action, StockResult r) {
        ra.addFlashAttribute("successMessage",
                action + ": " + r.productName() + " (" + r.previousQuantity() + " -> " + r.newQuantity() + ")");
        if (r.outOfStock()) {
            ra.addFlashAttribute("warningMessage", r.productName() + " is now OUT OF STOCK.");
        } else if (r.lowStock()) {
            ra.addFlashAttribute("warningMessage", r.productName() + " is low on stock: "
                    + r.newQuantity() + " left (minimum " + r.minStockAlert() + ").");
        }
    }
}