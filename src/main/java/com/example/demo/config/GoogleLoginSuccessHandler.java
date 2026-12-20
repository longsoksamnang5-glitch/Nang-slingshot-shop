package com.example.demo.config;

import com.example.demo.Controller.AuthController;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {

    public static final String PENDING_GOOGLE_EMAIL = "PENDING_GOOGLE_EMAIL";
    public static final String PENDING_GOOGLE_NAME = "PENDING_GOOGLE_NAME";

    private final AuthenticationSuccessHandler loginSuccessHandler;

    public GoogleLoginSuccessHandler(
            @Qualifier("loginSuccessHandler") AuthenticationSuccessHandler loginSuccessHandler) {
        this.loginSuccessHandler = loginSuccessHandler;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                       Authentication authentication) throws IOException, ServletException {
        boolean needsSignup = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_GOOGLE_SIGNUP"));
        if (!needsSignup) {
            loginSuccessHandler.onAuthenticationSuccess(request, response, authentication);
            return;
        }

        if (!(authentication.getPrincipal() instanceof OidcUser googleUser)) {
            response.sendRedirect(request.getContextPath() + "/login?googleError");
            return;
        }
        String email = googleUser.getAttribute("email");
        String fullName = googleUser.getAttribute("name");
        if (email == null || email.isBlank()) {
            response.sendRedirect(request.getContextPath() + "/login?googleError");
            return;
        }

        HttpSession session = request.getSession(true);
        session.setAttribute(PENDING_GOOGLE_EMAIL, email);
        session.setAttribute(PENDING_GOOGLE_NAME,
                fullName == null || fullName.isBlank() ? email : fullName);
        SecurityContextHolder.clearContext();
        session.removeAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        response.sendRedirect(request.getContextPath() + "/google-signup");
    }
}
