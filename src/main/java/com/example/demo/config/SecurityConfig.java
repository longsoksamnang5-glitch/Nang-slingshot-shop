package com.example.demo.config;

import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.service.CartService;
import com.example.demo.service.EmailVerificationService;
import com.example.demo.service.LoginAttemptService;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import java.util.Map;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger logger = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** Admin and Staff go to the dashboard. Customers go to the cart if it has items, otherwise to the shop. */
    public AuthenticationSuccessHandler loginSuccessHandler() {
        return (request, response, authentication) -> {
            boolean isStaff = authentication.getAuthorities().stream()
                    .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                            || a.getAuthority().equals("ROLE_STAFF"));
            HttpSession session = request.getSession(false);
            String target;
            if (isStaff) {
                target = "/admin/dashboard";
            } else if (cartHasItems(session)) {
                target = "/cart";
            } else {
                target = "/";
            }
            response.sendRedirect(request.getContextPath() + target);
        };
    }

    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler(CartService cartService,
                                                           EmailVerificationService verificationService,
                                                           ApplicationUserRepository userRepository,
                                                           LoginAttemptService loginAttemptService) {
        return (request, response, authentication) -> {
            HttpSession session = request.getSession(false);
            if (session == null) {
                session = request.getSession(true);
            }

            ApplicationUser user = userRepository.findByUsernameIgnoreCase(authentication.getName())
                    .or(() -> userRepository.findByEmailIgnoreCase(authentication.getName()))
                    .or(() -> userRepository.findByCustomerEmailIgnoreCase(authentication.getName()))
                    .orElse(null);
            if (user == null) {
                response.sendRedirect(request.getContextPath() + "/login?error");
                return;
            }
            String email = user.getEmail();
            if ((email == null || email.isBlank()) && user.getCustomer() != null) {
                email = user.getCustomer().getEmail();
            }
            if (email == null || email.isBlank()) {
                SecurityContextHolder.clearContext();
                response.sendRedirect(request.getContextPath() + "/login?emailRequired");
                return;
            }

            try {
                verificationService.sendCodeForUsername(user.getUsername(), EmailAuthPurpose.LOGIN);
                session.setAttribute(com.example.demo.Controller.AuthController.PENDING_LOGIN_SESSION_KEY,
                        user.getUsername());
                session.setAttribute(com.example.demo.Controller.AuthController.PENDING_PURPOSE_SESSION_KEY,
                        EmailAuthPurpose.LOGIN.name());
                session.setAttribute(com.example.demo.Controller.AuthController.PENDING_REMEMBER_ME_SESSION_KEY,
                        "true".equals(request.getParameter("remember-me")));
                loginAttemptService.recordSuccess(LoginFailureHandler.key(request));
                SecurityContextHolder.clearContext();
                session.removeAttribute(org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
                response.sendRedirect(request.getContextPath() + "/verify-email");
            } catch (IllegalStateException ex) {
                logger.warn("Email verification login failed ({}): {}",
                        ex.getClass().getName(), ex.getMessage());
                response.sendRedirect(request.getContextPath() + "/login?emailError");
            }
        };
    }

    @Bean
    public OtpAwareRememberMeServices rememberMeServices(
            @Value("${app.security.remember-me-key:}") String configuredKey,
            org.springframework.security.core.userdetails.UserDetailsService userDetailsService) {
        return new OtpAwareRememberMeServices(configuredKey, userDetailsService);
    }

    @Bean
    public LoginFailureHandler loginFailureHandler(LoginAttemptService attempts) {
        return new LoginFailureHandler(attempts);
    }

    private static boolean cartHasItems(HttpSession session) {
        return session != null
                && session.getAttribute(CartService.SESSION_KEY) instanceof Map<?, ?> cart
                && !cart.isEmpty();
    }

    private static void writeApiError(HttpServletResponse response, int status,
                                      String error, String message) {
        response.setStatus(status);
        response.setContentType("application/json");
        try {
            response.getWriter().write("""
                    {"timestamp":"%s","status":%d,"error":"%s","message":"%s","errors":[]}
                    """.formatted(java.time.Instant.now(), status, error, message));
        } catch (java.io.IOException ignored) {
            // The security response is already marked failed.
        }
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           AuthenticationSuccessHandler loginSuccessHandler,
                                           ApplicationUserRepository userRepository,
                                           ApiRequestContentFilter apiRequestContentFilter,
                                           OtpAwareRememberMeServices rememberMeServices,
                                           LoginFailureHandler loginFailureHandler,
                                           LoginAttemptService loginAttemptService,
                                           java.time.Clock clock,
                                           ObjectProvider<ClientRegistrationRepository> clientRegistrations,
                                           GoogleOidcUserService googleOidcUserService,
                                           GoogleLoginSuccessHandler googleLoginSuccessHandler) throws Exception {
        http
            .csrf(csrf -> csrf.ignoringRequestMatchers(request -> {
                String path = request.getRequestURI().substring(request.getContextPath().length());
                if (!path.startsWith("/api/")) {
                    return false;
                }
                boolean protectedAuctionWrite = "POST".equalsIgnoreCase(request.getMethod())
                        && path.matches("/api/(auctions/[^/]+/(bids|proxy-maximum)|auction-winners/[^/]+/purchase)");
                return !protectedAuctionWrite;
            }))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/css/**", "/js/**", "/images/**", "/uploads/**").permitAll()
                .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                .requestMatchers("/login", "/register", "/google-signup", "/verify-email", "/verify-email/**",
                        "/auth/**",
                        "/forgot-password", "/reset-password", "/error").permitAll()
                .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/logout",
                        "/api/auth/verify-email", "/api/auth/resend-verification").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/auctions/*/bid")
                        .hasRole("CUSTOMER")
                .requestMatchers("/my-bids", "/auction-winners/*/purchase").hasRole("CUSTOMER")
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/auctions/*/my-state").hasRole("CUSTOMER")
                .requestMatchers(org.springframework.http.HttpMethod.POST,
                        "/admin/auctions/*/bids/*/void").hasRole("ADMIN")
                .requestMatchers(org.springframework.http.HttpMethod.POST,
                        "/api/auctions/*/bids", "/api/auctions/*/proxy-maximum",
                        "/api/auction-winners/*/purchase").hasRole("CUSTOMER")
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/me/auction-bids", "/api/me/auction-wins").hasRole("CUSTOMER")
                .requestMatchers(org.springframework.http.HttpMethod.POST,
                        "/api/admin/auctions/*/bids/*/void").hasRole("ADMIN")
                .requestMatchers("/api/admin/auctions/**", "/api/admin/auction-winners/**",
                        "/api/admin/second-hand-products/**").hasAnyRole("ADMIN", "STAFF")
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/auctions", "/api/auctions/**").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.GET,
                        "/api/categories", "/api/categories/**",
                        "/api/products", "/api/products/**").permitAll()
                .requestMatchers(org.springframework.http.HttpMethod.POST,
                        "/api/categories/**", "/api/products/**").hasAnyRole("ADMIN", "STAFF")
                .requestMatchers(org.springframework.http.HttpMethod.PUT,
                        "/api/categories/**", "/api/products/**").hasAnyRole("ADMIN", "STAFF")
                .requestMatchers(org.springframework.http.HttpMethod.DELETE,
                        "/api/categories/**", "/api/products/**").hasAnyRole("ADMIN", "STAFF")
                .requestMatchers("/api/cart/**").hasRole("CUSTOMER")
                .requestMatchers("/api/payments/**").hasAnyRole("ADMIN", "STAFF")
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/orders/**").authenticated()
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/orders").authenticated()
                .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/orders/**").authenticated()
                // Admin-only areas
                .requestMatchers("/admin/users/**", "/admin/settings/**").hasRole("ADMIN")
                // Everything else in the dashboard: Admin or Staff
                .requestMatchers("/admin/**").hasAnyRole("ADMIN", "STAFF")
                .requestMatchers("/api/**").authenticated()
                // Customer-only pages
                .requestMatchers("/account/**", "/checkout/**", "/my-orders/**").hasRole("CUSTOMER")
                // Public shop pages (the cart works without an account)
                .anyRequest().permitAll()
            )
            // Signs out disabled users and applies role changes on the next request
            .addFilterBefore(new UserStatusFilter(userRepository), AuthorizationFilter.class)
            .addFilterBefore(apiRequestContentFilter, AuthorizationFilter.class)
            .exceptionHandling(exceptions -> exceptions
                .authenticationEntryPoint((request, response, authenticationException) -> {
                    if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
                        writeApiError(response, 401, "Unauthorized", "Not logged in");
                    } else {
                        response.sendRedirect(request.getContextPath() + "/login");
                    }
                })
                .accessDeniedHandler((request, response, accessDeniedException) -> {
                    if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
                        writeApiError(response, 403, "Forbidden", "You do not have permission");
                    } else {
                        response.sendError(403);
                    }
                })
            )
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(loginSuccessHandler)
                .failureHandler(loginFailureHandler)
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .addLogoutHandler((request, response, authentication) ->
                        rememberMeServices.clearCookie(request, response))
                .permitAll()
            )
            .rememberMe(remember -> remember
                    .rememberMeServices(rememberMeServices)
                    .rememberMeParameter("remember-me")
                    .tokenValiditySeconds(14 * 24 * 60 * 60)
            );
        ClientRegistrationRepository registrations = clientRegistrations.getIfAvailable();
        if (registrations != null) {
            http.oauth2Login(oauth2 -> oauth2
                    .loginPage("/login")
                    .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(
                            new GoogleAuthorizationRequestResolver(registrations)))
                    .userInfoEndpoint(userInfo -> userInfo.oidcUserService(googleOidcUserService))
                    .successHandler(googleLoginSuccessHandler)
                    .failureUrl("/login?googleError")
            );
        }
        http.addFilterBefore(new LoginRateLimitFilter(loginAttemptService),
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(new AuthSendCodeRateLimitFilter(clock),
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}