package com.example.demo.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistrationRateLimitFilterTest {

    @Test
    void limitsWebAndApiRegistrationRequestsPerIp() throws Exception {
        RegistrationRateLimitFilter filter = new RegistrationRateLimitFilter(
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

        for (int requestNumber = 1; requestNumber <= 10; requestNumber++) {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setMethod("POST");
            request.setServletPath("/register");
            request.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse response = new MockHttpServletResponse();
            FilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertEquals(200, response.getStatus());
        }

        MockHttpServletRequest apiRequest = new MockHttpServletRequest();
        apiRequest.setMethod("POST");
        apiRequest.setServletPath("/api/auth/register");
        apiRequest.setRemoteAddr("203.0.113.10");
        MockHttpServletResponse apiResponse = new MockHttpServletResponse();
        filter.doFilter(apiRequest, apiResponse, new MockFilterChain());

        assertEquals(429, apiResponse.getStatus());
        assertEquals("60", apiResponse.getHeader("Retry-After"));
        assertTrue(apiResponse.getContentAsString().contains("Too many registration attempts"));

        MockHttpServletRequest webRequest = new MockHttpServletRequest();
        webRequest.setMethod("POST");
        webRequest.setServletPath("/register");
        webRequest.setRemoteAddr("203.0.113.11");
        for (int requestNumber = 1; requestNumber <= 10; requestNumber++) {
            filter.doFilter(webRequest, new MockHttpServletResponse(), new MockFilterChain());
        }
        MockHttpServletResponse webResponse = new MockHttpServletResponse();
        filter.doFilter(webRequest, webResponse, new MockFilterChain());
        assertEquals(302, webResponse.getStatus());
        assertEquals("/register?rateLimited", webResponse.getRedirectedUrl());
    }
}
