package com.example.demo.config;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

public class UserStatusFilter extends OncePerRequestFilter {

    private final ApplicationUserRepository userRepository;

    public UserStatusFilter(ApplicationUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/css/") || path.startsWith("/js/")
                || path.startsWith("/images/") || path.startsWith("/uploads/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)) {
            Optional<ApplicationUser> found = userRepository.findByUsername(auth.getName());

            if (found.isEmpty() || !found.get().isEnabled()) {
                // Disabled or removed: end the session. The request continues as an anonymous visitor.
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
            } else if (!found.get().isEmailVerified()) {
                SecurityContextHolder.clearContext();
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.removeAttribute(
                            org.springframework.security.web.context.HttpSessionSecurityContextRepository
                                    .SPRING_SECURITY_CONTEXT_KEY);
                }
            } else {
                String expected = "ROLE_" + found.get().getRole().name();
                boolean sameRole = auth.getAuthorities().size() == 1
                        && auth.getAuthorities().iterator().next().getAuthority().equals(expected);
                if (!sameRole) {
                    // The role was changed after login: use the current one for this request
                    SecurityContextHolder.getContext().setAuthentication(
                            UsernamePasswordAuthenticationToken.authenticated(
                                    auth.getPrincipal(), auth.getCredentials(),
                                    List.of(new SimpleGrantedAuthority(expected))));
                }
            }
        }
        chain.doFilter(request, response);
    }
}