package com.example.demo.Controller;

import com.example.demo.dto.ForgotPasswordForm;
import com.example.demo.dto.ResetPasswordForm;
import com.example.demo.enums.EmailAuthPurpose;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import com.example.demo.service.EmailVerificationService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class PasswordRecoveryController {

    private final EmailVerificationService verificationService;
    private final AccountService accountService;

    public PasswordRecoveryController(EmailVerificationService verificationService,
                                      AccountService accountService) {
        this.verificationService = verificationService;
        this.accountService = accountService;
    }

    @InitBinder
    public void trimEmail(WebDataBinder binder) {
        StringTrimmerEditor trimmer = new StringTrimmerEditor(true);
        for (String field : new String[]{"email", "code"}) {
            binder.registerCustomEditor(String.class, field, trimmer);
        }
    }

    @GetMapping("/forgot-password")
    public String forgotPage(Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new ForgotPasswordForm());
        }
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String sendResetCode(@Valid @ModelAttribute("form") ForgotPasswordForm form,
                                BindingResult result,
                                Model model,
                                RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) {
            return "forgot-password";
        }

        try {
            verificationService.sendCodeForEmail(form.getEmail(), EmailAuthPurpose.PASSWORD_RESET);
        } catch (IllegalArgumentException ignored) {
            // Use the same response for unknown addresses to prevent account enumeration.
        } catch (IllegalStateException ex) {
            model.addAttribute("errorMessage",
                    "We could not send a reset code right now. Check email settings and try again.");
            return "forgot-password";
        }
        redirectAttributes.addFlashAttribute("sentMessage",
                "If the address belongs to an account, a reset code has been sent.");
        return "redirect:/forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetPage(Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new ResetPasswordForm());
        }
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String reset(@Valid @ModelAttribute("form") ResetPasswordForm form,
                        BindingResult result,
                        Model model,
                        RedirectAttributes redirectAttributes) {
        if (!result.hasErrors() && !form.getNewPassword().equals(form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "The passwords do not match");
        }
        if (result.hasErrors()) {
            return "reset-password";
        }

        try {
            accountService.validatePassword(form.getNewPassword());
            if (verificationService.verifyCodeByEmail(form.getEmail(), form.getCode(),
                    EmailAuthPurpose.PASSWORD_RESET).isEmpty()) {
                model.addAttribute("errorMessage", "The code is invalid, expired, or has reached the attempt limit.");
                return "reset-password";
            }
            accountService.resetPassword(form.getEmail(), form.getNewPassword());
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "reset-password";
        }
        redirectAttributes.addAttribute("passwordReset", "");
        return "redirect:/login";
    }
}
