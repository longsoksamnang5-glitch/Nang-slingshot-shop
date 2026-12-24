package com.example.demo.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RememberMeCookieServicesTest {

    @Test
    void rememberMeCookieIsIssuedAfterPasswordAuthentication() {
        RememberMeCookieServices services = new RememberMeCookieServices(
                "test-secret-key", username -> User.withUsername(username)
                .password("{noop}Password123")
                .roles("CUSTOMER")
                .build());
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setParameter("remember-me", "true");
        MockHttpServletResponse response = new MockHttpServletResponse();
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        "sam", null, List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

        services.loginSuccess(request, response, authentication);
        assertTrue(hasActiveRememberMeCookie(response));

        MockHttpServletResponse logoutResponse = new MockHttpServletResponse();
        services.clearCookie(request, logoutResponse);
        assertFalse(hasActiveRememberMeCookie(logoutResponse));
    }

    private static boolean hasActiveRememberMeCookie(MockHttpServletResponse response) {
        return Arrays.stream(response.getCookies())
                .anyMatch(cookie -> "remember-me".equals(cookie.getName()) && cookie.getMaxAge() != 0);
    }
}
