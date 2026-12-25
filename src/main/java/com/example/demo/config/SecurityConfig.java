package com.example.demo.config;

import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.service.CartService;
import com.example.demo.service.LoginAttemptService;
import com.example.demo.Entity.ApplicationUser;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationSuccessHandler loginSuccessHandler(CartService cartService,
                                                           ApplicationUserRepository userRepository,
                                                           LoginAttemptService loginAttemptService) {
        return (request, response, authentication) -> {
            HttpSession session = request.getSession(true);
            ApplicationUser user = userRepository.findByUsernameIgnoreCase(authentication.getName())
                    .or(() -> userRepository.findByEmailIgnoreCase(authentication.getName()))
                    .or(() -> userRepository.findByCustomerEmailIgnoreCase(authentication.getName()))
                    .orElse(null);
            if (user == null) {
                response.sendRedirect(request.getContextPath() + "/login?error");
                return;
            }
            loginAttemptService.recordSuccess(LoginFailureHandler.key(request));
            if ("CUSTOMER".equals(user.getRole().name())) {
                cartService.mergeSessionCart(user.getUsername(), session);
                String target = cartService.count(session, authentication) > 0 ? "/cart" : "/";
                response.sendRedirect(request.getContextPath() + target);
            } else {
                response.sendRedirect(request.getContextPath() + "/admin/dashboard");
            }
        };
    }

    @Bean
    public RememberMeCookieServices rememberMeServices(
            @Value("${app.security.remember-me-key:}") String configuredKey,
            org.springframework.security.core.userdetails.UserDetailsService userDetailsService) {
        return new RememberMeCookieServices(configuredKey, userDetailsService);
    }

    @Bean
    public LoginFailureHandler loginFailureHandler(LoginAttemptService attempts) {
        return new LoginFailureHandler(attempts);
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
                                           RememberMeCookieServices rememberMeServices,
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
                boolean protectedSecondHandWrite = path.matches("/api/admin/second-hand-products(?:/[^/]+)?")
                        && ("POST".equalsIgnoreCase(request.getMethod())
                        || "PUT".equalsIgnoreCase(request.getMethod()));
                return !protectedAuctionWrite && !protectedSecondHandWrite;
            }))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/css/**", "/js/**", "/images/**", "/uploads/**").permitAll()
                .requestMatchers(
                        "/auctions", "/auctions/**", "/my-bids",
                        "/auction-winners", "/auction-winners/**",
                        "/admin/auctions", "/admin/auctions/**",
                        "/admin/auction-winners", "/admin/auction-winners/**",
                        "/api/auctions", "/api/auctions/**",
                        "/api/auction-winners", "/api/auction-winners/**",
                        "/api/admin/auctions", "/api/admin/auctions/**",
                        "/api/admin/auction-winners", "/api/admin/auction-winners/**",
                        "/api/me/auction-bids", "/api/me/auction-wins").permitAll()
                .requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                .requestMatchers("/login", "/register", "/google-signup",
                        "/forgot-password", "/reset-password", "/error").permitAll()
                .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/logout").permitAll()
                .requestMatchers("/api/admin/second-hand-products/**").hasAnyRole("ADMIN", "STAFF")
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
                .requestMatchers("/admin/feedback/**").hasRole("ADMIN")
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
        http.addFilterBefore(new RegistrationRateLimitFilter(clock),
                org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}