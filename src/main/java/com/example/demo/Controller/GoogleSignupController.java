package com.example.demo.Controller;

import com.example.demo.config.GoogleLoginSuccessHandler;
import com.example.demo.dto.GoogleSignupForm;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import com.example.demo.service.EmailVerificationService;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class GoogleSignupController {

    private final AccountService accountService;
    private final EmailVerificationService verificationService;

    public GoogleSignupController(AccountService accountService,
                                  EmailVerificationService verificationService) {
        this.accountService = accountService;
        this.verificationService = verificationService;
    }

    @GetMapping("/google-signup")
    public String page(HttpSession session, Model model) {
        String email = pendingValue(session, GoogleLoginSuccessHandler.PENDING_GOOGLE_EMAIL);
        String fullName = pendingValue(session, GoogleLoginSuccessHandler.PENDING_GOOGLE_NAME);
        if (email == null || fullName == null) {
            return "redirect:/login";
        }
        model.addAttribute("email", email);
        model.addAttribute("fullName", fullName);
        model.addAttribute("form", new GoogleSignupForm());
        return "google-signup";
    }

    @PostMapping("/google-signup")
    public String register(@Valid @ModelAttribute("form") GoogleSignupForm form,
                           BindingResult result, HttpSession session, Model model) {
        String email = pendingValue(session, GoogleLoginSuccessHandler.PENDING_GOOGLE_EMAIL);
        String fullName = pendingValue(session, GoogleLoginSuccessHandler.PENDING_GOOGLE_NAME);
        if (email == null || fullName == null) {
            return "redirect:/login";
        }
        model.addAttribute("email", email);
        model.addAttribute("fullName", fullName);
        if (result.hasErrors()) {
            return "google-signup";
        }

        try {
            ApplicationUser user = accountService.registerGoogleCustomer(email, fullName, form.getPhone());
            verificationService.sendCodeForUsername(user.getUsername(), EmailAuthPurpose.LOGIN);
            session.removeAttribute(GoogleLoginSuccessHandler.PENDING_GOOGLE_EMAIL);
            session.removeAttribute(GoogleLoginSuccessHandler.PENDING_GOOGLE_NAME);
            AuthController.startLoginVerification(session, user.getUsername());
            return "redirect:/verify-email";
        } catch (BusinessException e) {
            result.reject("googleSignup", e.getMessage());
            return "google-signup";
        } catch (IllegalStateException e) {
            session.removeAttribute(GoogleLoginSuccessHandler.PENDING_GOOGLE_EMAIL);
            session.removeAttribute(GoogleLoginSuccessHandler.PENDING_GOOGLE_NAME);
            return "redirect:/login?emailError";
        }
    }

    private static String pendingValue(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof String ? (String) value : null;
    }
}
