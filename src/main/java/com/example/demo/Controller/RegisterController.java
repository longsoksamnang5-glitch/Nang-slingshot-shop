package com.example.demo.Controller;

import com.example.demo.dto.RegisterForm;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import com.example.demo.service.EmailVerificationService;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import java.security.Principal;

@Controller
public class RegisterController {

    private final AccountService accountService;
    private final EmailVerificationService verificationService;

    public RegisterController(AccountService accountService,
                              EmailVerificationService verificationService) {
        this.accountService = accountService;
        this.verificationService = verificationService;
    }

    @InitBinder("form")
    public void initBinder(WebDataBinder binder) {
        // Trim the text fields, but never the passwords
        StringTrimmerEditor trimmer = new StringTrimmerEditor(true);
        for (String field : new String[]{"fullName", "username", "email", "phone", "address"}) {
            binder.registerCustomEditor(String.class, field, trimmer);
        }
    }

    @GetMapping("/register")
    public String page(Principal principal,
                       @org.springframework.web.bind.annotation.RequestParam(
                               name = "continue", required = false) String continuePath,
                       HttpSession session, Model model) {
        if (principal != null) {
            return "redirect:/";
        }
        model.addAttribute("continuePath", AuthController.rememberAuctionReturn(session, continuePath));
        model.addAttribute("form", new RegisterForm());
        return "shop/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result,
                           Principal principal, HttpSession session, Model model) {
        if (principal != null) {
            return "redirect:/";
        }
        if (!result.hasErrors()) {
            if (!form.getPassword().equals(form.getConfirmPassword())) {
                result.rejectValue("confirmPassword", "mismatch", "The passwords do not match");
            } else if (accountService.usernameTaken(form.getUsername())) {
                result.rejectValue("username", "taken", "This username is already taken");
            } else {
                try {
                    accountService.register(form);
                    String username = form.getUsername().trim().toLowerCase(java.util.Locale.ROOT);
                    AuthController.startVerification(session, username, EmailAuthPurpose.REGISTRATION);
                    verificationService.sendCodeForUsername(username, EmailAuthPurpose.REGISTRATION);
                    return "redirect:/verify-email";
                } catch (BusinessException e) {
                    result.reject("business", e.getMessage());
                } catch (DataIntegrityViolationException e) {
                    result.rejectValue("username", "taken", "This username is already taken");
                } catch (IllegalStateException e) {
                    String username = form.getUsername().trim().toLowerCase(java.util.Locale.ROOT);
                    AuthController.startVerification(session, username, EmailAuthPurpose.REGISTRATION);
                    return verificationPending(e.getMessage(), form.getEmail(), model);
                }
            }
        }
        return "shop/register";
    }

    private String verificationPending(String message, String email, Model model) {
        model.addAttribute("errorMessage", message);
        model.addAttribute("emailMasked", maskEmail(email));
        model.addAttribute("purpose", EmailAuthPurpose.REGISTRATION.name());
        model.addAttribute("expiresAt", 0);
        model.addAttribute("resendAvailableAt", 0);
        model.addAttribute("hasActiveCode", false);
        return "verify-email";
    }

    private static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "your email";
        }
        String[] parts = email.split("@", 2);
        return (parts[0].length() <= 2 ? parts[0] : parts[0].substring(0, 2)) + "***@" + parts[1];
    }
}