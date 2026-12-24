package com.example.demo.Controller;

import com.example.demo.config.GoogleLoginSuccessHandler;
import com.example.demo.dto.GoogleSignupForm;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.exception.BusinessException;
import com.example.demo.service.AccountService;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.List;

@Controller
public class GoogleSignupController {

    private final AccountService accountService;
    private final AuthenticationSuccessHandler loginSuccessHandler;

    public GoogleSignupController(AccountService accountService,
                                  @Qualifier("loginSuccessHandler")
                                  AuthenticationSuccessHandler loginSuccessHandler) {
        this.accountService = accountService;
        this.loginSuccessHandler = loginSuccessHandler;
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
                           BindingResult result, HttpSession session, Model model,
                           HttpServletRequest request, HttpServletResponse response)
            throws IOException, ServletException {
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
            session.removeAttribute(GoogleLoginSuccessHandler.PENDING_GOOGLE_EMAIL);
            session.removeAttribute(GoogleLoginSuccessHandler.PENDING_GOOGLE_NAME);
            UsernamePasswordAuthenticationToken authentication =
                    UsernamePasswordAuthenticationToken.authenticated(
                            user.getUsername(),
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
            loginSuccessHandler.onAuthenticationSuccess(request, response, authentication);
            return null;
        } catch (BusinessException e) {
            result.reject("googleSignup", e.getMessage());
            return "google-signup";
        }
    }

    private static String pendingValue(HttpSession session, String key) {
        Object value = session.getAttribute(key);
        return value instanceof String ? (String) value : null;
    }
}
