package com.example.demo.Controller;

import com.example.demo.dto.SettingsForm;
import com.example.demo.service.OrderService;
import com.example.demo.service.SettingsService;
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
@RequestMapping("/admin/settings")
public class AdminSettingsController {

    private final SettingsService settingsService;
    private final OrderService orderService;

    public AdminSettingsController(SettingsService settingsService, OrderService orderService) {
        this.settingsService = settingsService;
        this.orderService = orderService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String page(Model model) {
        model.addAttribute("form", settingsService.getForm());
        return view(model);
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") SettingsForm form, BindingResult result,
                       Model model, RedirectAttributes ra, Principal principal) {
        if (result.hasErrors()) {
            return view(model);
        }
        settingsService.save(form, principal.getName());
        ra.addFlashAttribute("successMessage", "Settings saved. The website uses them straight away.");
        return "redirect:/admin/settings";
    }

    private String view(Model model) {
        model.addAttribute("deductAtLabel", orderService.getDeductAtLabel());
        return "admin/setting/index";
    }
}