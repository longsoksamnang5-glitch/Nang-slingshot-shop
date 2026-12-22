package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.Entity.EmailVerificationCode;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import com.example.demo.Repository.EmailVerificationCodeRepository;
import com.example.demo.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VerificationCodeServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Mock EmailVerificationCodeRepository codeRepository;
    @Mock ApplicationUserRepository userRepository;
    @Mock CustomerRepository customerRepository;
    @Mock EmailService emailService;

    private PasswordEncoder passwordEncoder;
    private VerificationCodeService service;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        service = new VerificationCodeService(codeRepository, userRepository, customerRepository, emailService,
                passwordEncoder, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void sendsSixDigitCodeAndStoresOnlyItsBcryptHash() {
        when(codeRepository.lockByEmail("sam@gmail.com")).thenReturn(Optional.empty());
        when(codeRepository.saveAndFlush(any(EmailVerificationCode.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(VerificationCodeService.SendStatus.ACCEPTED,
                service.sendCode(" SAM@GMAIL.COM "));

        ArgumentCaptor<EmailVerificationCode> codeCaptor =
                ArgumentCaptor.forClass(EmailVerificationCode.class);
        verify(codeRepository).saveAndFlush(codeCaptor.capture());
        EmailVerificationCode savedCode = codeCaptor.getValue();
        assertTrue(savedCode.getCodeHash().startsWith("$2"));
        assertEquals(NOW.plusSeconds(300), savedCode.getExpiresAt());
        assertEquals(NOW, savedCode.getCreatedAt());

        ArgumentCaptor<String> sentCode = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationCode(eq("sam@gmail.com"), sentCode.capture());
        assertTrue(sentCode.getValue().matches("[0-9]{6}"));
        assertTrue(passwordEncoder.matches(sentCode.getValue(), savedCode.getCodeHash()));
    }

    @Test
    void rateLimitsRequestsWithinSixtySeconds() {
        EmailVerificationCode current = code("sam@gmail.com", "123456");
        current.setCreatedAt(NOW.minusSeconds(30));
        when(codeRepository.lockByEmail("sam@gmail.com")).thenReturn(Optional.of(current));

        assertEquals(VerificationCodeService.SendStatus.RATE_LIMITED,
                service.sendCode("sam@gmail.com"));

        verify(codeRepository, never()).saveAndFlush(any(EmailVerificationCode.class));
        verify(emailService, never()).sendVerificationCode(anyString(), anyString());
    }

    @Test
    void sendsCodeToUnknownGmailWithoutRevealingAccountState() {
        when(codeRepository.lockByEmail("unknown@gmail.com")).thenReturn(Optional.empty());
        when(codeRepository.saveAndFlush(any(EmailVerificationCode.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(VerificationCodeService.SendStatus.ACCEPTED,
                service.sendCode("unknown@gmail.com"));

        ArgumentCaptor<EmailVerificationCode> codeCaptor =
                ArgumentCaptor.forClass(EmailVerificationCode.class);
        verify(codeRepository).saveAndFlush(codeCaptor.capture());
        assertTrue(codeCaptor.getValue().getCodeHash().startsWith("$2"));
        verify(emailService).sendVerificationCode(eq("unknown@gmail.com"), matches("[0-9]{6}"));
    }

    @Test
    void createsAndAuthenticatesCustomerAccountAfterUnknownGmailCodeIsVerified() {
        EmailVerificationCode storedCode = code("new.customer@gmail.com", "123456");
        when(codeRepository.lockByEmail("new.customer@gmail.com")).thenReturn(Optional.of(storedCode));
        when(userRepository.findByEmailIgnoreCase("new.customer@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.findByCustomerEmailIgnoreCase("new.customer@gmail.com")).thenReturn(Optional.empty());
        when(customerRepository.findByEmailIgnoreCase("new.customer@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsernameIgnoreCase(anyString())).thenReturn(false);
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            customer.setId(42L);
            return customer;
        });
        when(userRepository.saveAndFlush(any(ApplicationUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(userRepository.save(any(ApplicationUser.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        VerificationCodeService.VerificationResult result =
                service.verifyCode("new.customer@gmail.com", "123456");

        assertTrue(result.isVerified());
        assertEquals(Role.CUSTOMER, result.user().getRole());
        assertTrue(result.user().isEnabled());
        assertTrue(result.user().isEmailVerified());
        assertEquals("new.customer@gmail.com", result.user().getEmail());
        assertTrue(result.user().getUsername().startsWith("new.customer-"));
        assertTrue(result.user().getPasswordHash().startsWith("$2"));
        assertNotNull(result.user().getCustomer());
        assertEquals("new.customer@gmail.com", result.user().getCustomer().getEmail());
        assertEquals("000000000", result.user().getCustomer().getPhone());
        assertTrue(storedCode.isUsed());
    }

    @Test
    void consumesCorrectCodeButRejectsDisabledAccount() {
        ApplicationUser disabledUser = user();
        disabledUser.setEnabled(false);
        EmailVerificationCode storedCode = code("sam@gmail.com", "123456");
        when(codeRepository.lockByEmail("sam@gmail.com")).thenReturn(Optional.of(storedCode));
        when(userRepository.findByEmailIgnoreCase("sam@gmail.com")).thenReturn(Optional.of(disabledUser));

        VerificationCodeService.VerificationResult result =
                service.verifyCode("sam@gmail.com", "123456");

        assertEquals(VerificationCodeService.VerificationStatus.DISABLED, result.status());
        assertNull(result.user());
        assertTrue(storedCode.isUsed());
    }

    @Test
    void successfulVerificationConsumesCodeAndMarksEmailVerified() {
        ApplicationUser user = user();
        EmailVerificationCode storedCode = code("sam@gmail.com", "123456");
        when(codeRepository.lockByEmail("sam@gmail.com")).thenReturn(Optional.of(storedCode));
        when(userRepository.findByEmailIgnoreCase("sam@gmail.com")).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        VerificationCodeService.VerificationResult result =
                service.verifyCode("sam@gmail.com", "123456");

        assertTrue(result.isVerified());
        assertSame(user, result.user());
        assertTrue(storedCode.isUsed());
        assertTrue(user.isEmailVerified());
        verify(codeRepository).save(storedCode);
        verify(userRepository).save(user);
    }

    @Test
    void fifthIncorrectAttemptLocksTheCode() {
        EmailVerificationCode storedCode = code("sam@gmail.com", "123456");
        when(codeRepository.lockByEmail("sam@gmail.com")).thenReturn(Optional.of(storedCode));

        for (int attempt = 1; attempt <= 5; attempt++) {
            VerificationCodeService.VerificationResult result =
                    service.verifyCode("sam@gmail.com", "000000");
            assertEquals(attempt == 5
                            ? VerificationCodeService.VerificationStatus.TOO_MANY_ATTEMPTS
                            : VerificationCodeService.VerificationStatus.INVALID,
                    result.status());
        }

        assertEquals(5, storedCode.getAttempts());
        verify(codeRepository, times(5)).save(storedCode);
    }

    @Test
    void rejectsExpiredCode() {
        EmailVerificationCode storedCode = code("sam@gmail.com", "123456");
        storedCode.setExpiresAt(NOW.minusSeconds(1));
        when(codeRepository.lockByEmail("sam@gmail.com")).thenReturn(Optional.of(storedCode));

        VerificationCodeService.VerificationResult result =
                service.verifyCode("sam@gmail.com", "123456");

        assertEquals(VerificationCodeService.VerificationStatus.EXPIRED, result.status());
        verify(codeRepository, never()).save(storedCode);
    }

    @Test
    void rejectsNonGmailAddress() {
        assertThrows(VerificationCodeService.InvalidGmailAddressException.class,
                () -> service.sendCode("sam@example.com"));
    }

    @Test
    void rejectsMalformedAndOversizedGmailAddresses() {
        assertThrows(VerificationCodeService.InvalidGmailAddressException.class,
                () -> service.sendCode(".sam@gmail.com"));
        assertThrows(VerificationCodeService.InvalidGmailAddressException.class,
                () -> service.sendCode("sam..test@gmail.com"));
        assertThrows(VerificationCodeService.InvalidGmailAddressException.class,
                () -> service.sendCode("sam.@gmail.com"));
        assertThrows(VerificationCodeService.InvalidGmailAddressException.class,
                () -> service.sendCode("a".repeat(65) + "@gmail.com"));
        assertThrows(VerificationCodeService.InvalidGmailAddressException.class,
                () -> service.sendCode("a".repeat(246) + "@gmail.com"));
    }

    private ApplicationUser user() {
        ApplicationUser user = new ApplicationUser();
        user.setId(17L);
        user.setUsername("sam");
        user.setEmail("sam@gmail.com");
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        user.setEmailVerified(false);
        return user;
    }

    private EmailVerificationCode code(String email, String rawCode) {
        EmailVerificationCode code = new EmailVerificationCode();
        code.setEmail(email);
        code.setCodeHash(passwordEncoder.encode(rawCode));
        code.setExpiresAt(NOW.plusSeconds(300));
        code.setCreatedAt(NOW.minusSeconds(61));
        return code;
    }
}
