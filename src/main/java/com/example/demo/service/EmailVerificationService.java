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
        ApplicationUser user = findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        sendCode(user, purpose);
    }

    @Transactional
    public void sendCodeForUsername(String username, EmailAuthPurpose purpose) {
        ApplicationUser user = userRepository.findByUsernameIgnoreCase(username)
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        sendCode(user, purpose);
    }

    @Transactional(readOnly = true)
    public TokenStatus getStatus(String username, EmailAuthPurpose purpose) {
        return userRepository.findByUsernameIgnoreCase(username)
                .flatMap(user -> tokenRepository.findByUserIdAndPurpose(user.getId(), purpose))
                .map(token -> new TokenStatus(
                        token.getExpiresAt(),
                        token.getLastSentAt().plus(resendDelay),
                        token.getAttemptCount(),
                        token.getExpiresAt().isAfter(Instant.now())
                                && token.getAttemptCount() < MAX_ATTEMPTS))
                .orElseGet(() -> new TokenStatus(null, Instant.EPOCH, 0, false));
    }

    @Transactional
    public Optional<ApplicationUser> verifyCode(String username, String code, EmailAuthPurpose purpose) {
        ApplicationUser user = userRepository.findByUsernameIgnoreCase(username).orElse(null);
        return verifyCode(user, code, purpose);
    }

    @Transactional
    public Optional<ApplicationUser> verifyCodeByEmail(String email, String code, EmailAuthPurpose purpose) {
        return verifyCode(findByEmail(email).orElse(null), code, purpose);
    }

    private Optional<ApplicationUser> verifyCode(ApplicationUser user,
                                                  String code,
                                                  EmailAuthPurpose purpose) {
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
        if (purpose == EmailAuthPurpose.REGISTRATION || purpose == EmailAuthPurpose.EMAIL_CHANGE) {
            user.setEmailVerified(true);
            userRepository.save(user);
        }
        return Optional.of(user);
    }

    private void sendCode(ApplicationUser user, EmailAuthPurpose purpose) {
        boolean verifiesNewEmail = purpose == EmailAuthPurpose.REGISTRATION
                || purpose == EmailAuthPurpose.EMAIL_CHANGE;
        if (verifiesNewEmail && user.isEmailVerified()) {
            throw new IllegalStateException("This email is already verified");
        }
        if (!verifiesNewEmail && !user.isEmailVerified()) {
            throw new IllegalStateException("Verify this email before continuing");
        }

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

        sendEmail(email, code, purpose);
    }

    private void sendEmail(String email, String code, EmailAuthPurpose purpose) {
        String subject = switch (purpose) {
            case REGISTRATION -> "Verify your NANG Slingshot Shop account";
            case EMAIL_CHANGE -> "Verify your updated email address";
            case LOGIN -> "Your NANG Slingshot Shop sign-in code";
            case PASSWORD_RESET -> "Your NANG Slingshot Shop password reset code";
        };
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromAddress);
            helper.setTo(email);
            helper.setSubject(subject);
            helper.setText("""
                    Your verification code is: %s

                    This code expires in 5 minutes. If you did not request it, ignore this email.
                    """.formatted(code), false);
            mailSender.send(message);
        } catch (MessagingException | MailException ex) {
            logger.warn("Email verification mail send failed ({}): {}",
                    ex.getClass().getName(), ex.getMessage());
            throw new IllegalStateException(
                    "Could not send the verification email. Check SMTP settings and try again.", ex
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

    public record TokenStatus(Instant expiresAt, Instant resendAvailableAt,
                              int attempts, boolean active) {
    }
}
