package com.example.demo.Controller;

import com.example.demo.Entity.Supplier;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.SupplierService;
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
@RequestMapping("/admin/suppliers")
public class AdminSupplierController {

    private final SupplierService supplierService;

    public AdminSupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @InitBinder("supplier")
    public void initBinder(WebDataBinder binder) {
        binder.setDisallowedFields("id");
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("supplier", new Supplier());
        model.addAttribute("suppliers", supplierService.findAll());
        return "admin/suppliers/list";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("supplier") Supplier supplier, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (result.hasErrors()) {
            model.addAttribute("suppliers", supplierService.findAll());
            return "admin/suppliers/list";
        }
        supplierService.create(supplier, principal.getName());
        ra.addFlashAttribute("successMessage", "Supplier added");
        return "redirect:/admin/suppliers";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra, Principal principal) {
        try {
            supplierService.delete(id, principal.getName());
            ra.addFlashAttribute("successMessage", "Supplier deleted");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/suppliers";
    }
}