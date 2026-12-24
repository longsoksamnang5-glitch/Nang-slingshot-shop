package com.example.demo.Controller;

import com.example.demo.dto.ChangePasswordForm;
import com.example.demo.dto.ProfileForm;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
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
@RequestMapping("/account")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    /** Trim the profile fields. Passwords are never trimmed (no binder for "passwordForm"). */
    @InitBinder("profileForm")
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String page(Principal principal, Model model, RedirectAttributes ra) {
        try {
            model.addAttribute("profileForm", accountService.getProfileForm(principal.getName()));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/";
        }
        model.addAttribute("passwordForm", new ChangePasswordForm());
        return "shop/account";
    }

    @PostMapping("/profile")
    public String saveProfile(@Valid @ModelAttribute("profileForm") ProfileForm form, BindingResult result,
                              Principal principal, Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                accountService.updateProfile(principal.getName(), form);
                ra.addFlashAttribute("successMessage", "Your details were saved.");
                return "redirect:/account";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        model.addAttribute("passwordForm", new ChangePasswordForm());
        return "shop/account";
    }

    @PostMapping("/password")
    public String changePassword(@Valid @ModelAttribute("passwordForm") ChangePasswordForm form,
                                 BindingResult result, Principal principal, Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                accountService.changePassword(principal.getName(), form);
                ra.addFlashAttribute("successMessage", "Your password was changed.");
                return "redirect:/account";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        try {
            model.addAttribute("profileForm", accountService.getProfileForm(principal.getName()));
        } catch (BusinessException e) {
            ra.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/";
        }
        return "shop/account";
    }
}