package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.EmailVerificationCode;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.EmailVerificationCodeRepository;
import com.example.demo.enums.Role;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class VerificationCodeService {

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(5);
    private static final Duration RESEND_DELAY = Duration.ofSeconds(60);
    private static final int MAX_ATTEMPTS = 5;
    private static final Pattern GMAIL_LOCAL_PART = Pattern.compile("[a-z0-9.+-]{1,64}");
    private static final Pattern SIX_DIGIT_CODE = Pattern.compile("[0-9]{6}");

    private final EmailVerificationCodeRepository codeRepository;
    private final ApplicationUserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public VerificationCodeService(EmailVerificationCodeRepository codeRepository,
                                  ApplicationUserRepository userRepository,
                                  CustomerRepository customerRepository,
                                  EmailService emailService,
                                  PasswordEncoder passwordEncoder,
                                  Clock clock) {
        this.codeRepository = codeRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public SendStatus sendCode(String address) {
        String email = normalizeGmail(address);
        emailService.validateConfiguration();
        Instant now = clock.instant();

        EmailVerificationCode storedCode = codeRepository.lockByEmail(email)
                .orElseGet(EmailVerificationCode::new);
        if (storedCode.getCreatedAt() != null
                && storedCode.getCreatedAt().plus(RESEND_DELAY).isAfter(now)) {
            return SendStatus.RATE_LIMITED;
        }

        String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
        storedCode.setEmail(email);
        storedCode.setCodeHash(passwordEncoder.encode(code));
        storedCode.setExpiresAt(now.plus(CODE_LIFETIME));
        storedCode.setAttempts(0);
        storedCode.setUsed(false);
        storedCode.setCreatedAt(now);
        codeRepository.saveAndFlush(storedCode);

        emailService.sendVerificationCode(email, code);
        return SendStatus.ACCEPTED;
    }

    @Transactional
    public VerificationResult verifyCode(String address, String code) {
        String email = normalizeGmail(address);
        EmailVerificationCode storedCode = codeRepository.lockByEmail(email).orElse(null);
        if (storedCode == null) {
            return VerificationResult.failure(VerificationStatus.INVALID);
        }
        if (!storedCode.getExpiresAt().isAfter(clock.instant())) {
            return VerificationResult.failure(VerificationStatus.EXPIRED);
        }
        if (storedCode.isUsed()) {
            return VerificationResult.failure(VerificationStatus.USED);
        }
        if (storedCode.getAttempts() >= MAX_ATTEMPTS) {
            return VerificationResult.failure(VerificationStatus.TOO_MANY_ATTEMPTS);
        }

        boolean matches = code != null && SIX_DIGIT_CODE.matcher(code).matches()
                && passwordEncoder.matches(code, storedCode.getCodeHash());
        if (!matches) {
            storedCode.setAttempts(storedCode.getAttempts() + 1);
            codeRepository.save(storedCode);
            return VerificationResult.failure(storedCode.getAttempts() >= MAX_ATTEMPTS
                    ? VerificationStatus.TOO_MANY_ATTEMPTS
                    : VerificationStatus.INVALID);
        }

        storedCode.setUsed(true);
        codeRepository.save(storedCode);
        ApplicationUser user = findUser(email).orElseGet(() -> createCustomerAccount(email));
        if (!user.isEnabled()) {
            return VerificationResult.failure(VerificationStatus.DISABLED);
        }
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            user.setEmail(email);
        }
        if (!user.isEmailVerified()) {
            user.setEmailVerified(true);
        }
        userRepository.save(user);
        return VerificationResult.success(user);
    }

    @Scheduled(fixedDelayString = "${app.email-verification.cleanup-interval-ms:60000}")
    @Transactional
    public void deleteExpiredCodes() {
        codeRepository.deleteExpired(clock.instant());
    }

    private Optional<ApplicationUser> findUser(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .or(() -> userRepository.findByCustomerEmailIgnoreCase(email));
    }

    private ApplicationUser createCustomerAccount(String email) {
        String localPart = email.substring(0, email.indexOf('@'));
        Customer customer = customerRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            Customer created = new Customer();
            created.setFullName(displayName(localPart));
            created.setPhone("000000000");
            created.setEmail(email);
            return created;
        });
        if (customer.getFullName() == null || customer.getFullName().isBlank()) {
            customer.setFullName(displayName(localPart));
        }
        if (customer.getPhone() == null || customer.getPhone().isBlank()) {
            customer.setPhone("000000000");
        }
        if (customer.getEmail() == null || customer.getEmail().isBlank()) {
            customer.setEmail(email);
        }
        customerRepository.save(customer);

        ApplicationUser user = new ApplicationUser();
        user.setUsername(uniqueUsername(localPart));
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setFullName(customer.getFullName());
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        user.setEmail(email);
        user.setEmailVerified(true);
        user.setCustomer(customer);
        return userRepository.saveAndFlush(user);
    }

    private String uniqueUsername(String localPart) {
        String base = localPart.replaceAll("[^a-z0-9._-]", "-");
        if (base.length() > 40) {
            base = base.substring(0, 40);
        }
        if (base.length() < 3) {
            base = "gmail-user";
        }
        String username;
        do {
            username = base + "-" + UUID.randomUUID().toString().substring(0, 8);
        } while (userRepository.existsByUsernameIgnoreCase(username));
        return username;
    }

    private static String displayName(String localPart) {
        String name = localPart.replaceAll("[.+_-]+", " ").trim();
        return name.isBlank() ? "Gmail Customer" : name;
    }

    private static String normalizeGmail(String address) {
        String email = address == null ? "" : address.trim().toLowerCase(Locale.ROOT);
        int atIndex = email.indexOf('@');
        if (email.length() > 254
                || atIndex < 1
                || atIndex > 64
                || !email.substring(atIndex).equals("@gmail.com")) {
            throw new InvalidGmailAddressException();
        }
        String localPart = email.substring(0, atIndex);
        if (!GMAIL_LOCAL_PART.matcher(localPart).matches()
                || localPart.startsWith(".")
                || localPart.endsWith(".")
                || localPart.contains("..")) {
            throw new InvalidGmailAddressException();
        }
        return email;
    }

    public enum SendStatus {
        ACCEPTED,
        RATE_LIMITED
    }

    public enum VerificationStatus {
        VERIFIED,
        INVALID,
        EXPIRED,
        USED,
        TOO_MANY_ATTEMPTS,
        DISABLED
    }

    public record VerificationResult(VerificationStatus status, ApplicationUser user) {
        private static VerificationResult success(ApplicationUser user) {
            return new VerificationResult(VerificationStatus.VERIFIED, user);
        }

        private static VerificationResult failure(VerificationStatus status) {
            return new VerificationResult(status, null);
        }

        public boolean isVerified() {
            return status == VerificationStatus.VERIFIED;
        }
    }

    public static class InvalidGmailAddressException extends IllegalArgumentException {
        public InvalidGmailAddressException() {
            super("Enter a valid @gmail.com address.");
        }
    }
}
