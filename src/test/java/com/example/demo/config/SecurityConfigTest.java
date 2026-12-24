package com.example.demo.config;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.enums.Role;
import com.example.demo.service.CartService;
import com.example.demo.service.LoginAttemptService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityConfigTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void adminIsRedirectedToTheDashboardAfterLogin() throws Exception {
        assertLoginRedirect("ROLE_ADMIN", "/admin/dashboard");
    }

    @Test
    void staffIsRedirectedToTheDashboardAfterLogin() throws Exception {
        assertLoginRedirect("ROLE_STAFF", "/admin/dashboard");
    }

    @Test
    void customerIsRedirectedToTheShopAfterLogin() throws Exception {
        assertLoginRedirect("ROLE_CUSTOMER", "/");
    }

    @Test
    void passwordEncoderStoresBcryptHashesAndVerifiesPasswords() {
        PasswordEncoder passwordEncoder = securityConfig.passwordEncoder();
        String rawPassword = "ExamplePass123";

        String encodedPassword = passwordEncoder.encode(rawPassword);

        assertNotEquals(rawPassword, encodedPassword);
        assertTrue(passwordEncoder.matches(rawPassword, encodedPassword));
    }

    private void assertLoginRedirect(String role, String expectedPath) throws Exception {
        CartService cartService = mock(CartService.class);
        ApplicationUserRepository userRepository = mock(ApplicationUserRepository.class);
        LoginAttemptService loginAttemptService = mock(LoginAttemptService.class);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("test-user");
        user.setRole(Role.valueOf(role.substring("ROLE_".length())));
        user.setEmailVerified(false);
        when(userRepository.findByUsernameIgnoreCase("test-user")).thenReturn(Optional.of(user));
        when(cartService.count(any(), any())).thenReturn(0);
        AuthenticationSuccessHandler handler =
                securityConfig.loginSuccessHandler(cartService, userRepository, loginAttemptService);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        "test-user",
                        "",
                        List.of(new SimpleGrantedAuthority(role)));

        handler.onAuthenticationSuccess(request, response, authentication);

        assertEquals(expectedPath, response.getRedirectedUrl());
    }
}
