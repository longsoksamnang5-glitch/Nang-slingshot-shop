package com.example.demo.Controller;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.enums.Role;
import com.example.demo.service.CartService;
import com.example.demo.service.VerificationCodeService;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailCodeAuthControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void sendResponseDoesNotChangeWhenRequestIsRateLimited() {
        VerificationCodeService verificationService = mock(VerificationCodeService.class);
        EmailCodeAuthController controller =
                new EmailCodeAuthController(verificationService, mock(CartService.class));
        when(verificationService.sendCode("sam@gmail.com"))
                .thenReturn(VerificationCodeService.SendStatus.ACCEPTED,
                        VerificationCodeService.SendStatus.RATE_LIMITED);

        var firstResponse = controller.sendCode("sam@gmail.com", null, new MockHttpSession());
        var secondResponse = controller.sendCode("sam@gmail.com", null, new MockHttpSession());

        assertEquals(firstResponse.getStatusCode(), secondResponse.getStatusCode());
        assertEquals(firstResponse.getBody(), secondResponse.getBody());
    }

    @Test
    void verificationFailureExplainsTheCodeState() {
        VerificationCodeService verificationService = mock(VerificationCodeService.class);
        EmailCodeAuthController controller =
                new EmailCodeAuthController(verificationService, mock(CartService.class));
        when(verificationService.verifyCode("sam@gmail.com", "123456"))
                .thenReturn(
                        new VerificationCodeService.VerificationResult(
                                VerificationCodeService.VerificationStatus.INVALID, null),
                        new VerificationCodeService.VerificationResult(
                                VerificationCodeService.VerificationStatus.EXPIRED, null),
                        new VerificationCodeService.VerificationResult(
                                VerificationCodeService.VerificationStatus.USED, null),
                        new VerificationCodeService.VerificationResult(
                                VerificationCodeService.VerificationStatus.TOO_MANY_ATTEMPTS, null));

        var invalidResponse = controller.verifyCode(
                "sam@gmail.com", "123456", null, new MockHttpServletRequest());
        var expiredResponse = controller.verifyCode(
                "sam@gmail.com", "123456", null, new MockHttpServletRequest());
        var usedResponse = controller.verifyCode(
                "sam@gmail.com", "123456", null, new MockHttpServletRequest());
        var attemptsResponse = controller.verifyCode(
                "sam@gmail.com", "123456", null, new MockHttpServletRequest());

        assertEquals(401, invalidResponse.getStatusCode().value());
        assertEquals(401, expiredResponse.getStatusCode().value());
        assertEquals(401, usedResponse.getStatusCode().value());
        assertEquals(401, attemptsResponse.getStatusCode().value());
        assertEquals("The verification code is incorrect.", invalidResponse.getBody().message());
        assertEquals("The verification code has expired. Request a new code.",
                expiredResponse.getBody().message());
        assertEquals("This verification code has already been used. Request a new code.",
                usedResponse.getBody().message());
        assertEquals("Too many incorrect attempts. Request a new code.",
                attemptsResponse.getBody().message());
    }

    @Test
    void successfulVerificationCreatesAuthenticatedSessionAndPreservesAuctionReturn() {
        VerificationCodeService verificationService = mock(VerificationCodeService.class);
        CartService cartService = mock(CartService.class);
        EmailCodeAuthController controller =
                new EmailCodeAuthController(verificationService, cartService);

        ApplicationUser user = new ApplicationUser();
        user.setUsername("sam");
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        user.setEmailVerified(true);
        when(verificationService.verifyCode("sam@gmail.com", "123456"))
                .thenReturn(new VerificationCodeService.VerificationResult(
                        VerificationCodeService.VerificationStatus.VERIFIED, user));
        when(cartService.count(any(HttpSession.class), any())).thenReturn(0);

        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        String oldSessionId = session.getId();
        AuthController.rememberAuctionReturn(session, "/auctions/42");

        var response = controller.verifyCode("sam@gmail.com", "123456", null, request);

        assertEquals(200, response.getStatusCode().value());
        assertNotEquals(oldSessionId, session.getId());
        assertEquals("/auctions/42", response.getBody().redirectUrl());
        SecurityContext context = (SecurityContext) session.getAttribute(
                HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertEquals("sam", context.getAuthentication().getName());
        assertSame(context, SecurityContextHolder.getContext());
        verify(cartService).mergeSessionCart(eq("sam"), eq(session));
    }
}
