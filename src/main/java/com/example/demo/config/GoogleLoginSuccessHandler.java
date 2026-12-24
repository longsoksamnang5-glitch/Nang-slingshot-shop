package com.example.demo.config;

import com.example.demo.Controller.AuthController;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

@Component
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {

    public static final String PENDING_GOOGLE_EMAIL = "PENDING_GOOGLE_EMAIL";
    public static final String PENDING_GOOGLE_NAME = "PENDING_GOOGLE_NAME";

    private final AuthenticationSuccessHandler loginSuccessHandler;
    private final ApplicationUserRepository userRepository;

    public GoogleLoginSuccessHandler(
            @Qualifier("loginSuccessHandler") AuthenticationSuccessHandler loginSuccessHandler,
            ApplicationUserRepository userRepository) {
        this.loginSuccessHandler = loginSuccessHandler;
        this.userRepository = userRepository;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                       Authentication authentication) throws IOException, ServletException {
        boolean needsSignup = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_GOOGLE_SIGNUP"));
        if (!needsSignup) {
            if (!(authentication.getPrincipal() instanceof OidcUser googleUser)) {
                response.sendRedirect(request.getContextPath() + "/login?googleError");
                return;
            }
            String email = googleUser.getAttribute("email");
            ApplicationUser user = email == null ? null : userRepository.findByEmailIgnoreCase(email)
                    .or(() -> userRepository.findByCustomerEmailIgnoreCase(email))
                    .orElse(null);
            if (user == null || !user.isEnabled()
                    || !Boolean.TRUE.equals(user.getEmailVerified())) {
                SecurityContextHolder.clearContext();
                response.sendRedirect(request.getContextPath() + "/login?googleError");
                return;
            }

            UsernamePasswordAuthenticationToken appAuthentication =
                    UsernamePasswordAuthenticationToken.authenticated(
                            user.getUsername(),
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(appAuthentication);
            SecurityContextHolder.setContext(context);
            HttpSession session = request.getSession(true);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
            loginSuccessHandler.onAuthenticationSuccess(request, response, appAuthentication);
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
