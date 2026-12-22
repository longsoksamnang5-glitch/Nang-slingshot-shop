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

class AuthSendCodeRateLimitFilterTest {

    @Test
    void limitsSendCodeRequestsPerIpAndLeavesOtherRequestsAlone() throws Exception {
        AuthSendCodeRateLimitFilter filter = new AuthSendCodeRateLimitFilter(
                Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

        for (int requestNumber = 1; requestNumber <= 11; requestNumber++) {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setMethod("POST");
            request.setServletPath("/auth/send-code");
            request.setRemoteAddr("203.0.113.10");
            MockHttpServletResponse response = new MockHttpServletResponse();
            FilterChain chain = new MockFilterChain();

            filter.doFilter(request, response, chain);

            assertEquals(requestNumber <= 10 ? 200 : 429, response.getStatus());
        }

        MockHttpServletRequest unrelated = new MockHttpServletRequest();
        unrelated.setMethod("POST");
        unrelated.setServletPath("/auth/verify-code");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(unrelated, response, new MockFilterChain());

        assertEquals(200, response.getStatus());
    }
}
