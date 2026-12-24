package com.example.demo.service;

import com.example.demo.dto.ChangePasswordForm;
import com.example.demo.dto.ProfileForm;
import com.example.demo.dto.RegisterForm;
import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.enums.Role;
import com.example.demo.exception.BusinessException;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock ApplicationUserRepository userRepository;
    @Mock CustomerRepository customerRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuditService auditService;

    @InjectMocks AccountService accountService;

    private ApplicationUser customerUser() {
        Customer customer = new Customer();
        customer.setId(7L);
        customer.setFullName("Mara");
        customer.setPhone("012345678");

        ApplicationUser user = new ApplicationUser();
        user.setId(3L);
        user.setUsername("mara");
        user.setFullName("Mara");
        user.setRole(Role.CUSTOMER);
        user.setPasswordHash("old-hash");
        user.setCustomer(customer);
        return user;
    }

    private ChangePasswordForm passwords(String current, String next, String confirm) {
        ChangePasswordForm form = new ChangePasswordForm();
        form.setCurrentPassword(current);
        form.setNewPassword(next);
        form.setConfirmPassword(confirm);
        return form;
    }

    @Test
    void aWrongCurrentPasswordIsRejectedAndNothingChanges() {
        ApplicationUser user = customerUser();
        when(userRepository.findWithCustomerByUsername("mara")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Wrong1234", "old-hash")).thenReturn(false);

        assertThrows(BusinessException.class,
                () -> accountService.changePassword("mara", passwords("Wrong1234", "NewPass123", "NewPass123")));

        assertEquals("old-hash", user.getPasswordHash());
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void theCorrectCurrentPasswordStoresTheNewHash() {
        ApplicationUser user = customerUser();
        when(userRepository.findWithCustomerByUsername("mara")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPass123", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass123")).thenReturn("new-hash");

        accountService.changePassword("mara", passwords("OldPass123", "NewPass123", "NewPass123"));

        assertEquals("new-hash", user.getPasswordHash());
        verify(userRepository).save(user);
    }

    @Test
    void theNewPasswordMustDifferFromTheCurrentOne() {
        ApplicationUser user = customerUser();
        when(userRepository.findWithCustomerByUsername("mara")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Same12345", "old-hash")).thenReturn(true);

        assertThrows(BusinessException.class,
                () -> accountService.changePassword("mara", passwords("Same12345", "Same12345", "Same12345")));

        assertEquals("old-hash", user.getPasswordHash());
    }

    @Test
    void mismatchedOrWeakNewPasswordsAreRejectedBeforeTheDatabaseIsTouched() {
        assertThrows(BusinessException.class,
                () -> accountService.changePassword("mara", passwords("OldPass123", "NewPass123", "NewPass124")));
        assertThrows(BusinessException.class,
                () -> accountService.changePassword("mara", passwords("OldPass123", "onlyletters", "onlyletters")));

        verifyNoInteractions(userRepository, passwordEncoder);
    }

    @Test
    void updatingTheProfileChangesTheCustomerAndTheLoginName() {
        ApplicationUser user = customerUser();
        when(userRepository.findWithCustomerByUsername("mara")).thenReturn(Optional.of(user));

        ProfileForm form = new ProfileForm();
        form.setFullName("  Mara Sok  ");
        form.setPhone(" 098 111 222 ");
        form.setEmail("   ");
        form.setAddress("12 Street 51, Phnom Penh");

        accountService.updateProfile("mara", form);

        assertEquals("Mara Sok", user.getCustomer().getFullName());
        assertEquals("098 111 222", user.getCustomer().getPhone());
        assertNull(user.getCustomer().getEmail());
        assertEquals("12 Street 51, Phnom Penh", user.getCustomer().getAddress());
        assertEquals("Mara Sok", user.getFullName());
        verify(customerRepository).save(user.getCustomer());
    }

    @Test
    void anAccountWithoutAProfileCannotBeEdited() {
        ApplicationUser user = customerUser();
        user.setCustomer(null);
        when(userRepository.findWithCustomerByUsername("mara")).thenReturn(Optional.of(user));

        assertThrows(BusinessException.class, () -> accountService.getProfileForm("mara"));
    }

    @Test
    void newlyRegisteredAccountRemainsUnverifiedWithoutBlockingPasswordLogin() {
        RegisterForm form = new RegisterForm();
        form.setFullName("Sam User");
        form.setUsername("sam");
        form.setEmail("sam@example.com");
        form.setPhone("012345678");
        form.setPassword("Password123");
        form.setConfirmPassword("Password123");
        when(userRepository.existsByUsernameIgnoreCase("sam")).thenReturn(false);
        when(customerRepository.existsByEmailIgnoreCase("sam@example.com")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("sam@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Password123")).thenReturn("password-hash");

        accountService.register(form);

        ArgumentCaptor<ApplicationUser> savedUser = ArgumentCaptor.forClass(ApplicationUser.class);
        verify(userRepository).saveAndFlush(savedUser.capture());
        assertFalse(savedUser.getValue().isEmailVerified());
        assertEquals("sam@example.com", savedUser.getValue().getEmail());
    }

    @Test
    void duplicateUsernameDoesNotCreateAnotherCustomer() {
        RegisterForm form = registrationForm();
        when(userRepository.existsByUsernameIgnoreCase("sam")).thenReturn(true);

        assertThrows(BusinessException.class, () -> accountService.register(form));

        verifyNoInteractions(customerRepository, passwordEncoder, auditService);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void duplicateEmailDoesNotCreateAnotherCustomer() {
        RegisterForm form = registrationForm();
        when(userRepository.existsByUsernameIgnoreCase("sam")).thenReturn(false);
        when(customerRepository.existsByEmailIgnoreCase("sam@example.com")).thenReturn(true);

        assertThrows(BusinessException.class, () -> accountService.register(form));

        verify(customerRepository, never()).save(any());
        verify(userRepository, never()).saveAndFlush(any());
        verifyNoInteractions(passwordEncoder, auditService);
    }

    @Test
    void googleSignupCreatesAVerifiedCustomerWithAGeneratedUsername() {
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByCustomerEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        when(customerRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        when(userRepository.existsByUsernameIgnoreCase(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("random-password-hash");

        ApplicationUser user = accountService.registerGoogleCustomer(
                "sam@example.com", "Sam User", "012345678");

        assertTrue(user.isEmailVerified());
        assertEquals(Role.CUSTOMER, user.getRole());
        assertEquals("sam@example.com", user.getEmail());
        assertTrue(user.getUsername().startsWith("sam-"));
        assertEquals("012345678", user.getCustomer().getPhone());
        verify(userRepository).saveAndFlush(user);
        verify(auditService).log(user.getUsername(), "GOOGLE_CUSTOMER_REGISTERED",
                "Customer", null, "Sam User");
    }

    @Test
    void googleSignupLinksAnExistingCustomerProfileByVerifiedEmail() {
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByCustomerEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        Customer customer = new Customer();
        customer.setId(8L);
        customer.setFullName("Sam Existing");
        customer.setEmail("sam@example.com");
        customer.setPhone("012000000");
        when(customerRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(customer));
        when(customerRepository.save(customer)).thenReturn(customer);
        when(userRepository.existsByUsernameIgnoreCase(anyString())).thenReturn(false);
        when(passwordEncoder.encode(anyString())).thenReturn("random-password-hash");

        ApplicationUser user = accountService.registerGoogleCustomer(
                "sam@example.com", "Sam User", "012345678");

        assertSame(customer, user.getCustomer());
        assertEquals("Sam Existing", user.getFullName());
        assertEquals("012345678", customer.getPhone());
        verify(customerRepository).save(customer);
        verify(userRepository).saveAndFlush(user);
    }

    @Test
    void googleSignupCannotLinkAnUnverifiedPasswordAccount() {
        ApplicationUser user = customerUser();
        user.setEmail("old@example.com");
        user.setEmailVerified(false);
        user.getCustomer().setEmail("sam@example.com");
        when(userRepository.findByEmailIgnoreCase("sam@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByCustomerEmailIgnoreCase("sam@example.com")).thenReturn(Optional.of(user));

        assertThrows(BusinessException.class, () -> accountService.registerGoogleCustomer(
                "sam@example.com", "Sam User", "012345678"));

        assertEquals("old@example.com", user.getEmail());
        assertFalse(user.isEmailVerified());
        verify(customerRepository, never()).save(any());
        verify(userRepository, never()).save(any());
    }

    @Test
    void changingTheAccountEmailLeavesItUnverified() {
        ApplicationUser user = customerUser();
        user.setEmail("old@example.com");
        user.getCustomer().setEmail("old@example.com");
        when(userRepository.findWithCustomerByUsername("mara")).thenReturn(Optional.of(user));
        when(userRepository.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
        when(customerRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);

        ProfileForm form = new ProfileForm();
        form.setFullName("Mara");
        form.setPhone("012345678");
        form.setEmail("new@example.com");

        accountService.updateProfile("mara", form);

        assertEquals("new@example.com", user.getEmail());
        assertFalse(user.isEmailVerified());
    }

    private static RegisterForm registrationForm() {
        RegisterForm form = new RegisterForm();
        form.setFullName("Sam User");
        form.setUsername("sam");
        form.setEmail("sam@example.com");
        form.setPhone("012345678");
        form.setPassword("Password123");
        form.setConfirmPassword("Password123");
        return form;
    }
}