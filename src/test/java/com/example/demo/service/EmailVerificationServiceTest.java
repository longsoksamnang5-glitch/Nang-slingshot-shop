package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.EmailAuthToken;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.EmailAuthTokenRepository;
import com.example.demo.enums.EmailAuthPurpose;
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
    void validRegistrationCodeIsConsumedAndMarksTheAccountVerified() {
        ApplicationUser user = user();
        EmailAuthToken token = token(user, EmailAuthPurpose.REGISTRATION, "123456");
        when(userRepository.findByUsernameIgnoreCase("sam")).thenReturn(Optional.of(user));
        when(tokenRepository.lockByUserIdAndPurpose(17L, EmailAuthPurpose.REGISTRATION))
                .thenReturn(Optional.of(token));

        assertTrue(verificationService.verifyCode("sam", "123456",
                EmailAuthPurpose.REGISTRATION).isPresent());

        assertTrue(user.isEmailVerified());
        verify(tokenRepository).delete(token);
        verify(userRepository).save(user);
    }

    @Test
    void incorrectCodeIncrementsPersistentAttemptCount() {
        ApplicationUser user = user();
        EmailAuthToken token = token(user, EmailAuthPurpose.LOGIN, "123456");
        when(userRepository.findByUsernameIgnoreCase("sam")).thenReturn(Optional.of(user));
        when(tokenRepository.lockByUserIdAndPurpose(17L, EmailAuthPurpose.LOGIN))
                .thenReturn(Optional.of(token));

        assertTrue(verificationService.verifyCode("sam", "000000", EmailAuthPurpose.LOGIN).isEmpty());

        assertEquals(1, token.getAttemptCount());
        verify(tokenRepository).save(token);
        verify(tokenRepository, never()).delete(token);
    }

    @Test
    void expiredCodeIsRejectedAndRemoved() {
        ApplicationUser user = user();
        EmailAuthToken token = token(user, EmailAuthPurpose.LOGIN, "123456");
        token.setExpiresAt(Instant.now().minusSeconds(1));
        when(userRepository.findByUsernameIgnoreCase("sam")).thenReturn(Optional.of(user));
        when(tokenRepository.lockByUserIdAndPurpose(17L, EmailAuthPurpose.LOGIN))
                .thenReturn(Optional.of(token));

        assertTrue(verificationService.verifyCode("sam", "123456", EmailAuthPurpose.LOGIN).isEmpty());

        verify(tokenRepository).delete(token);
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
