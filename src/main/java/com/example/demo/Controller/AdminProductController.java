package com.example.demo.Controller;

import com.example.demo.dto.ProductForm;
import com.example.demo.Entity.Product;
import com.example.demo.enums.ProductStatus;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.CategoryService;
import com.example.demo.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequestMapping("/admin/products")
public class AdminProductController {

    private static final int PAGE_SIZE = 10;

    private final ProductService productService;
    private final CategoryService categoryService;

    public AdminProductController(ProductService productService, CategoryService categoryService) {
        this.productService = productService;
        this.categoryService = categoryService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        binder.setDisallowedFields("currentImageUrl", "currentStock");
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Long categoryId,
                       @RequestParam(required = false) ProductStatus status,
                       @RequestParam(required = false) String stock,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("products", productService.search(keyword, categoryId, status, stock, page, PAGE_SIZE));
        model.addAttribute("categories", categoryService.findAll());
        model.addAttribute("statuses", ProductStatus.values());
        model.addAttribute("keyword", keyword);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("status", status);
        model.addAttribute("stock", stock);
        return "admin/products/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new ProductForm());
        return formView(model, "/admin/products", "Add Product", false);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") ProductForm form, BindingResult result,
                         @RequestParam(value = "image", required = false) MultipartFile image,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                Product saved = productService.create(form, image, principal.getName());
                ra.addFlashAttribute("successMessage",
                        "Product \"" + saved.getName() + "\" created. Use Stock In to add stock.");
                return "redirect:/admin/products";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            } catch (DataIntegrityViolationException e) {
                result.reject("business", "Could not save the product. The SKU may already exist.");
            }
        }
        return formView(model, "/admin/products", "Add Product", false);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("form", productService.getForm(id));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/products";
        }
        return formView(model, "/admin/products/" + id, "Edit Product", true);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("form") ProductForm form, BindingResult result,
                         @RequestParam(value = "image", required = false) MultipartFile image,
                         Model model, RedirectAttributes ra, Principal principal) {
        try {
            if (!result.hasErrors()) {
                try {
                    productService.update(id, form, image, principal.getName());
                    ra.addFlashAttribute("successMessage", "Product updated");
                    return "redirect:/admin/products";
                } catch (BusinessException e) {
                    result.reject("business", e.getMessage());
                } catch (DataIntegrityViolationException e) {
                    result.reject("business", "Could not save the product. The SKU may already exist.");
                }
            }
            productService.populateReadOnlyFields(id, form);
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/products";
        }
        return formView(model, "/admin/products/" + id, "Edit Product", true);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra, Principal principal) {
        try {
            boolean deleted = productService.delete(id, principal.getName());
            ra.addFlashAttribute("successMessage", deleted
                    ? "Product deleted"
                    : "Product set to Inactive because it has order or stock history");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/products";
    }

    private String formView(Model model, String action, String title, boolean editMode) {
        model.addAttribute("categories", categoryService.findAll());
        model.addAttribute("statuses", ProductStatus.values());
        model.addAttribute("formAction", action);
        model.addAttribute("pageTitle", title);
        model.addAttribute("editMode", editMode);
        return "admin/products/form";
    }
}