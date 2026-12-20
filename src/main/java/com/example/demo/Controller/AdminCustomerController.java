package com.example.demo.Controller;

import com.example.demo.dto.CustomerForm;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.CustomerService;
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
@RequestMapping("/admin/customers")
public class AdminCustomerController {

    private static final int PAGE_SIZE = 15;

    private final CustomerService customerService;

    public AdminCustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        model.addAttribute("customers", customerService.search(keyword, page, PAGE_SIZE));
        model.addAttribute("keyword", keyword);
        return "admin/customers/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new CustomerForm());
        model.addAttribute("formAction", "/admin/customers");
        model.addAttribute("pageTitle", "Add Customer");
        return "admin/customers/form";
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") CustomerForm form, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                var customer = customerService.create(form, principal.getName());
                ra.addFlashAttribute("successMessage", "Customer added");
                return "redirect:/admin/customers/" + customer.getId();
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        model.addAttribute("formAction", "/admin/customers");
        model.addAttribute("pageTitle", "Add Customer");
        return "admin/customers/form";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("customer", customerService.getDetail(id));
            model.addAttribute("canDelete", customerService.canDelete(id));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/customers";
        }
        return "admin/customers/detail";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra, Principal principal) {
        try {
            customerService.delete(id, principal.getName());
            ra.addFlashAttribute("successMessage", "Customer deleted");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/customers/" + id;
        }
        return "redirect:/admin/customers";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("form", customerService.getForm(id));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/customers";
        }
        model.addAttribute("formAction", "/admin/customers/" + id);
        model.addAttribute("pageTitle", "Edit Customer");
        return formView(model, id);
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") CustomerForm form,
                         BindingResult result, Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                customerService.update(id, form, principal.getName());
                ra.addFlashAttribute("successMessage", "Customer updated");
                return "redirect:/admin/customers/" + id;
            } catch (BusinessException e) {
                ra.addFlashAttribute("errorMessage", e.getMessage());
                return "redirect:/admin/customers";
            }
        }
        model.addAttribute("formAction", "/admin/customers/" + id);
        model.addAttribute("pageTitle", "Edit Customer");
        return formView(model, id);
    }

    private String formView(Model model, Long id) {
        model.addAttribute("customerId", id);
        return "admin/customers/form";
    }
}