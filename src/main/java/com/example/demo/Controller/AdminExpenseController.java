package com.example.demo.Controller;

import com.example.demo.dto.ExpenseForm;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@Controller
@RequestMapping("/admin/expenses")
public class AdminExpenseController {

    private static final int PAGE_SIZE = 15;

    private final ExpenseService expenseService;

    public AdminExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String category,
                       @RequestParam(required = false) String from,
                       @RequestParam(required = false) String to,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);

        model.addAttribute("expenses", expenseService.search(keyword, category, fromDate, toDate, page, PAGE_SIZE));
        model.addAttribute("total", expenseService.total(keyword, category, fromDate, toDate));
        model.addAttribute("categories", ExpenseService.CATEGORIES);
        model.addAttribute("keyword", keyword);
        model.addAttribute("category", category);
        model.addAttribute("from", fromDate);
        model.addAttribute("to", toDate);
        return "admin/expenses/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("form", new ExpenseForm());
        return formView(model, "/admin/expenses", "Add Expense");
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("form") ExpenseForm form, BindingResult result,
                         Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                expenseService.create(form, principal.getName());
                ra.addFlashAttribute("successMessage", "Expense saved");
                return "redirect:/admin/expenses";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        return formView(model, "/admin/expenses", "Add Expense");
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("form", expenseService.getForm(id));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/admin/expenses";
        }
        return formView(model, "/admin/expenses/" + id, "Edit Expense");
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id, @Valid @ModelAttribute("form") ExpenseForm form,
                         BindingResult result, Model model, RedirectAttributes ra, Principal principal) {
        if (!result.hasErrors()) {
            try {
                expenseService.update(id, form, principal.getName());
                ra.addFlashAttribute("successMessage", "Expense updated");
                return "redirect:/admin/expenses";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        return formView(model, "/admin/expenses/" + id, "Edit Expense");
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes ra, Principal principal) {
        try {
            expenseService.delete(id, principal.getName());
            ra.addFlashAttribute("successMessage", "Expense deleted");
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/admin/expenses";
    }

    private String formView(Model model, String action, String title) {
        model.addAttribute("categories", ExpenseService.CATEGORIES);
        model.addAttribute("formAction", action);
        model.addAttribute("pageTitle", title);
        return "admin/expenses/form";
    }

    private static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}