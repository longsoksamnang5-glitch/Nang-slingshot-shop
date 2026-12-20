package com.example.demo.Controller;

import com.example.demo.Entity.Category;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;

@Controller
@RequestMapping("/admin/categories")
public class AdminCategoryController {

    private static final int PAGE_SIZE = 10;

    private final CategoryService categoryService;

    public AdminCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @InitBinder("category")
    public void initBinder(WebDataBinder binder) {
        binder.setDisallowedFields("id");
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String productFilter,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("categories",
                categoryService.search(keyword, productFilter, page, PAGE_SIZE));
        model.addAttribute("productCounts", categoryService.productCounts());
        model.addAttribute("keyword", keyword);
        model.addAttribute("productFilter", productFilter);
        return "admin/categories/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("category", new Category());
        return formView(model, "/admin/categories", "Add Category");
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("category") Category category, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                categoryService.create(category, principal.getName());
                ra.addFlashAttribute("successMessage", "Category created");
                return "redirect:/admin/categories";
            } catch (BusinessException e) {
                result.rejectValue("name", "duplicate", e.getMessage());
            }
        }
        return formView(model, "/admin/categories", "Add Category");
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("category", categoryService.findById(id));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/categories";
        }
        return formView(model, "/admin/categories/" + id, "Edit Category");
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("category") Category category,
                         BindingResult result, Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                categoryService.update(id, category, principal.getName());
                ra.addFlashAttribute("successMessage", "Category updated");
                return "redirect:/admin/categories";
            } catch (BusinessException e) {
                result.rejectValue("name", "duplicate", e.getMessage());
            }
        }
        return formView(model, "/admin/categories/" + id, "Edit Category");
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra, Principal principal) {
        try {
            categoryService.delete(id, principal.getName());
            ra.addFlashAttribute("successMessage", "Category deleted");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/categories";
    }

    private String formView(Model model, String action, String title) {
        model.addAttribute("formAction", action);
        model.addAttribute("pageTitle", title);
        return "admin/categories/form";
    }
}