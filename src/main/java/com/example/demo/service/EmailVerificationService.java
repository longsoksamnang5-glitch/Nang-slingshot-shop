package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.EmailAuthToken;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.EmailAuthTokenRepository;
import com.example.demo.enums.EmailAuthPurpose;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.MessagingException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

@Service
public class EmailVerificationService {

    private static final Logger logger = LoggerFactory.getLogger(EmailVerificationService.class);
    private static final int MAX_ATTEMPTS = 5;

    private final JavaMailSender mailSender;
    private final ApplicationUserRepository userRepository;
    private final EmailAuthTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();
    private final Duration tokenLifetime;
    private final Duration resendDelay;
    private final String fromAddress;

    public EmailVerificationService(JavaMailSender mailSender,
                                    ApplicationUserRepository userRepository,
                                    EmailAuthTokenRepository tokenRepository,
                                    PasswordEncoder passwordEncoder,
                                    @Value("${app.email-verification.ttl-minutes:5}") long ttlMinutes,
                                    @Value("${app.email-verification.resend-seconds:60}") long resendSeconds,
                                    @Value("${spring.mail.from:}") String fromAddress) {
        this.mailSender = mailSender;
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenLifetime = Duration.ofMinutes(ttlMinutes);
        this.resendDelay = Duration.ofSeconds(resendSeconds);
        this.fromAddress = fromAddress;
    }

    @Transactional
    public void sendCodeForEmail(String email, EmailAuthPurpose purpose) {
        requirePasswordResetPurpose(purpose);
        ApplicationUser user = findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        sendCode(user);
    }

    @Transactional
    public Optional<ApplicationUser> verifyCodeByEmail(String email, String code, EmailAuthPurpose purpose) {
        requirePasswordResetPurpose(purpose);
        ApplicationUser user = findByEmail(email).orElse(null);
        if (user == null) {
            return Optional.empty();
        }
        EmailAuthToken token = tokenRepository.lockByUserIdAndPurpose(user.getId(), purpose).orElse(null);
        if (token == null) {
            return Optional.empty();
        }
        if (!token.getExpiresAt().isAfter(Instant.now())) {
            tokenRepository.delete(token);
            return Optional.empty();
        }
        if (token.getAttemptCount() >= MAX_ATTEMPTS) {
            return Optional.empty();
        }
        if (code == null || !code.matches("[0-9]{6}")
                || !passwordEncoder.matches(code, token.getTokenHash())) {
            token.setAttemptCount(token.getAttemptCount() + 1);
            tokenRepository.save(token);
            return Optional.empty();
        }

        tokenRepository.delete(token);
        return Optional.of(user);
    }

    private void sendCode(ApplicationUser user) {
        EmailAuthPurpose purpose = EmailAuthPurpose.PASSWORD_RESET;
        Instant now = Instant.now();
        EmailAuthToken existing = tokenRepository.findByUserIdAndPurpose(user.getId(), purpose).orElse(null);
        if (existing != null && existing.getLastSentAt().plus(resendDelay).isAfter(now)) {
            throw new IllegalStateException("Please wait before requesting another code");
        }

        String email = getEmail(user);
        if (email == null || email.isBlank()) {
            throw new IllegalStateException("This account does not have an email address");
        }
        if (fromAddress == null || fromAddress.isBlank()) {
            throw new IllegalStateException(
                    "Email sending is not configured. Set BREVO_SMTP_LOGIN, BREVO_SMTP_KEY, and MAIL_FROM."
            );
        }

        String code = String.format("%06d", random.nextInt(1_000_000));
        EmailAuthToken token = existing == null ? new EmailAuthToken() : existing;
        token.setUser(user);
        token.setPurpose(purpose);
        token.setTokenHash(passwordEncoder.encode(code));
        token.setExpiresAt(now.plus(tokenLifetime));
        token.setLastSentAt(now);
        token.setAttemptCount(0);
        tokenRepository.save(token);

        sendEmail(email, code);
    }

    private static void requirePasswordResetPurpose(EmailAuthPurpose purpose) {
        if (purpose != EmailAuthPurpose.PASSWORD_RESET) {
            throw new IllegalArgumentException("Email codes are only available for password reset");
        }
    }

    private void sendEmail(String email, String code) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(email);
            helper.setSubject("Your NANG Slingshot Shop password reset code");
            helper.setText("""
                    Your password reset code is: %s

                    This code expires in 5 minutes. If you did not request it, ignore this email.
                    """.formatted(code), false);
            mailSender.send(message);
        } catch (MessagingException | MailException ex) {
            logger.warn("Password reset email send failed ({}): {}",
                    ex.getClass().getName(), ex.getMessage());
            throw new IllegalStateException(
                    "Could not send the password reset email. Check SMTP settings and try again.", ex
            );
        }
    }

    private Optional<ApplicationUser> findByEmail(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        return userRepository.findByEmailIgnoreCase(normalized)
                .or(() -> userRepository.findByCustomerEmailIgnoreCase(normalized));
    }

    private static String getEmail(ApplicationUser user) {
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            return user.getEmail().trim();
        }
        return user.getCustomer() == null ? null : user.getCustomer().getEmail();
    }

}
