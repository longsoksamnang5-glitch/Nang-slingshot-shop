package com.example.demo.Controller;

import com.example.demo.dto.ChangePasswordForm;
import com.example.demo.dto.ProfileForm;
import com.example.demo.enums.EmailAuthPurpose;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import com.example.demo.service.EmailVerificationService;
import jakarta.servlet.http.HttpSession;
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
    private final EmailVerificationService verificationService;

    public AccountController(AccountService accountService,
                             EmailVerificationService verificationService) {
        this.accountService = accountService;
        this.verificationService = verificationService;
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
                              Principal principal, Model model, RedirectAttributes ra,
                              HttpSession session) {
        if (!result.hasErrors()) {
            try {
                String previousEmail = accountService.getProfileForm(principal.getName()).getEmail();
                accountService.updateProfile(principal.getName(), form);
                if (!sameEmail(previousEmail, form.getEmail())) {
                    AuthController.startVerification(
                            session, principal.getName(), EmailAuthPurpose.EMAIL_CHANGE);
                    try {
                        verificationService.sendCodeForUsername(
                                principal.getName(), EmailAuthPurpose.EMAIL_CHANGE);
                    } catch (IllegalStateException e) {
                        ra.addFlashAttribute("errorMessage", e.getMessage());
                        return "redirect:/verify-email";
                    }
                    return "redirect:/verify-email";
                }
                ra.addFlashAttribute("successMessage", "Your details were saved.");
                return "redirect:/account";
            } catch (BusinessException e) {
                result.reject("business", e.getMessage());
            }
        }
        model.addAttribute("passwordForm", new ChangePasswordForm());
        return "shop/account";
    }

    private static boolean sameEmail(String first, String second) {
        String normalizedFirst = first == null || first.isBlank() ? null : first.trim();
        String normalizedSecond = second == null || second.isBlank() ? null : second.trim();
        return normalizedFirst == null ? normalizedSecond == null
                : normalizedFirst.equalsIgnoreCase(normalizedSecond);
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