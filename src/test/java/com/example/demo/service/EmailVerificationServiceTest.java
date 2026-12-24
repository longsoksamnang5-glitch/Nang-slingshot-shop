package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.EmailAuthToken;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.EmailAuthTokenRepository;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock JavaMailSender mailSender;
    @Mock ApplicationUserRepository userRepository;
    @Mock EmailAuthTokenRepository tokenRepository;

    private PasswordEncoder passwordEncoder;
    private EmailVerificationService verificationService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        verificationService = new EmailVerificationService(mailSender, userRepository, tokenRepository,
                passwordEncoder, 5, 60, "shop@example.com");
    }

    @Test
    void unverifiedAccountCanRequestPasswordResetCodeWithoutBecomingVerified() {
        ApplicationUser user = user();
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.findByUserIdAndPurpose(17L, EmailAuthPurpose.PASSWORD_RESET))
                .thenReturn(Optional.empty());
        when(mailSender.createMimeMessage()).thenReturn(mock(MimeMessage.class));

        verificationService.sendCodeForEmail("sam@example.com", EmailAuthPurpose.PASSWORD_RESET);

        assertFalse(user.isEmailVerified());
        verify(tokenRepository).save(argThat(token ->
                token.getPurpose() == EmailAuthPurpose.PASSWORD_RESET
                        && token.getUser() == user
                        && token.getExpiresAt().isAfter(Instant.now())));
    }

    @Test
    void validPasswordResetCodeIsConsumedWithoutMarkingEmailVerified() {
        ApplicationUser user = user();
        EmailAuthToken token = token(user, EmailAuthPurpose.PASSWORD_RESET, "123456");
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.lockByUserIdAndPurpose(17L, EmailAuthPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(token));

        assertTrue(verificationService.verifyCodeByEmail("sam@example.com", "123456",
                EmailAuthPurpose.PASSWORD_RESET).isPresent());

        assertFalse(user.isEmailVerified());
        verify(tokenRepository).delete(token);
    }

    @Test
    void incorrectCodeIncrementsPersistentAttemptCount() {
        ApplicationUser user = user();
        EmailAuthToken token = token(user, EmailAuthPurpose.PASSWORD_RESET, "123456");
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.lockByUserIdAndPurpose(17L, EmailAuthPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(token));

        assertTrue(verificationService.verifyCodeByEmail(
                "sam@example.com", "000000", EmailAuthPurpose.PASSWORD_RESET).isEmpty());

        assertEquals(1, token.getAttemptCount());
        verify(tokenRepository).save(token);
        verify(tokenRepository, never()).delete(token);
    }

    @Test
    void expiredCodeIsRejectedAndRemoved() {
        ApplicationUser user = user();
        EmailAuthToken token = token(user, EmailAuthPurpose.PASSWORD_RESET, "123456");
        token.setExpiresAt(Instant.now().minusSeconds(1));
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.lockByUserIdAndPurpose(17L, EmailAuthPurpose.PASSWORD_RESET))
                .thenReturn(Optional.of(token));

        assertTrue(verificationService.verifyCodeByEmail(
                "sam@example.com", "123456", EmailAuthPurpose.PASSWORD_RESET).isEmpty());

        verify(tokenRepository).delete(token);
    }

    @Test
    void nonPasswordResetPurposeIsRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                verificationService.sendCodeForEmail("sam@example.com", EmailAuthPurpose.REGISTRATION));
        assertThrows(IllegalArgumentException.class, () ->
                verificationService.verifyCodeByEmail(
                        "sam@example.com", "123456", EmailAuthPurpose.LOGIN));
        verifyNoInteractions(userRepository, tokenRepository, mailSender);
    }

    private ApplicationUser user() {
        ApplicationUser user = new ApplicationUser();
        user.setId(17L);
        user.setUsername("sam");
        user.setEmail("sam@example.com");
        user.setEmailVerified(false);
        return user;
    }

    private EmailAuthToken token(ApplicationUser user, EmailAuthPurpose purpose, String rawCode) {
        EmailAuthToken token = new EmailAuthToken();
        token.setUser(user);
        token.setPurpose(purpose);
        token.setTokenHash(passwordEncoder.encode(rawCode));
        token.setExpiresAt(Instant.now().plusSeconds(300));
        token.setLastSentAt(Instant.now().minusSeconds(61));
        return token;
    }
}
