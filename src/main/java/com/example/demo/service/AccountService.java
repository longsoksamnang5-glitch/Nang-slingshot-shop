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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AccountService {

    private static final Pattern PASSWORD_RULE =
            Pattern.compile("^(?=.*[A-Za-z])(?=.*\\d).{8,72}$");

    private final ApplicationUserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public AccountService(ApplicationUserRepository userRepository,
                          CustomerRepository customerRepository,
                          PasswordEncoder passwordEncoder,
                          AuditService auditService) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    // ---------------------------------------------------------------- register

    @Transactional(readOnly = true)
    public boolean usernameTaken(String username) {
        return userRepository.existsByUsernameIgnoreCase(normalize(username));
    }

    /**
     * Creates a customer profile and a CUSTOMER login for it.
     * Admin and Staff accounts cannot be created here.
     */
    @Transactional
    public void register(RegisterForm form) {
        String username = normalize(form.getUsername());
        String email = blankToNull(form.getEmail());

        if (form.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException("The password is too long. Use at most 72 bytes.");
        }
        if (userRepository.existsByUsernameIgnoreCase(username)) {
            throw new BusinessException("This username is already taken");
        }
        if (email != null && (customerRepository.existsByEmailIgnoreCase(email)
                || userRepository.existsByEmailIgnoreCase(email))) {
            throw new BusinessException("This email is already registered");
        }

        Customer customer = new Customer();
        customer.setFullName(form.getFullName().trim());
        customer.setPhone(form.getPhone().trim());
        customer.setEmail(email);
        customer.setAddress(blankToNull(form.getAddress()));
        customerRepository.save(customer);

        ApplicationUser user = new ApplicationUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setFullName(customer.getFullName());
        user.setRole(Role.CUSTOMER);
        user.setCustomer(customer);
        user.setEmail(email);
        user.setEmailVerified(false);
        userRepository.saveAndFlush(user);

        auditService.log(
                username,
                "CUSTOMER_REGISTERED",
                "Customer",
                customer.getId(),
                customer.getFullName()
        );
    }

    @Transactional
    public ApplicationUser registerGoogleCustomer(String email, String fullName, String phone) {
        String normalizedEmail = blankToNull(email);
        String normalizedName = blankToNull(fullName);
        String normalizedPhone = blankToNull(phone);
        if (normalizedEmail == null || !normalizedEmail.contains("@") || normalizedEmail.length() > 150) {
            throw new BusinessException("Google did not provide a supported email address");
        }
        if (normalizedName == null || normalizedName.length() > 150) {
            throw new BusinessException("Google did not provide a supported name");
        }
        if (normalizedPhone == null || normalizedPhone.length() > 30
                || !normalizedPhone.matches("[0-9+()\\-\\s]+")) {
            throw new BusinessException("Enter a valid phone number");
        }

        ApplicationUser existingUser = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .or(() -> userRepository.findByCustomerEmailIgnoreCase(normalizedEmail))
                .orElse(null);
        if (existingUser != null) {
            if (!existingUser.isEnabled()) {
                throw new BusinessException("This account is disabled");
            }
            if (!Boolean.TRUE.equals(existingUser.getEmailVerified())) {
                throw new BusinessException(
                        "An account already uses this email. Sign in with its username and password.");
            }
            return existingUser;
        }
        Customer customer = customerRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (customer == null) {
            customer = new Customer();
            customer.setFullName(normalizedName);
            customer.setEmail(normalizedEmail);
        }
        customer.setPhone(normalizedPhone);
        customerRepository.save(customer);

        String username = googleUsername(normalizedEmail);
        ApplicationUser user = new ApplicationUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
        user.setFullName(customer.getFullName());
        user.setRole(Role.CUSTOMER);
        user.setCustomer(customer);
        user.setEmail(normalizedEmail);
        user.setEmailVerified(true);
        userRepository.saveAndFlush(user);

        auditService.log(username, "GOOGLE_CUSTOMER_REGISTERED", "Customer",
                customer.getId(), customer.getFullName());
        return user;
    }

    // ------------------------------------------------------------- my account

    @Transactional(readOnly = true)
    public ProfileForm getProfileForm(String username) {
        Customer customer = customerOf(currentUser(username));

        ProfileForm form = new ProfileForm();
        form.setFullName(customer.getFullName());
        form.setPhone(customer.getPhone());
        form.setEmail(customer.getEmail());
        form.setAddress(customer.getAddress());
        return form;
    }

    @Transactional
    public void updateProfile(String username, ProfileForm form) {
        ApplicationUser user = currentUser(username);
        Customer customer = customerOf(user);
        String email = blankToNull(form.getEmail());
        String oldEmail = blankToNull(customer.getEmail());

        if (email != null
                && (customer.getEmail() == null || !email.equalsIgnoreCase(customer.getEmail()))) {
            boolean usedByAnotherUser = userRepository.findByEmailIgnoreCase(email)
                    .filter(existing -> !existing.getId().equals(user.getId()))
                    .isPresent();
            if (usedByAnotherUser || customerRepository.existsByEmailIgnoreCase(email)) {
                throw new BusinessException("This email is already registered");
            }
        }

        customer.setFullName(form.getFullName().trim());
        customer.setPhone(form.getPhone().trim());
        customer.setEmail(email);
        customer.setAddress(blankToNull(form.getAddress()));
        customerRepository.save(customer);

        user.setFullName(customer.getFullName());
        user.setEmail(customer.getEmail());
        if (!sameEmail(oldEmail, email)) {
            user.setEmailVerified(false);
        }
        userRepository.save(user);

        auditService.log(
                username,
                "PROFILE_UPDATED",
                "Customer",
                customer.getId(),
                customer.getFullName()
        );
    }

    /**
     * The customer proves who they are with the current password before
     * a new one is accepted.
     */
    @Transactional
    public void changePassword(String username, ChangePasswordForm form) {
        String next = form.getNewPassword();

        if (next == null || !next.equals(form.getConfirmPassword())) {
            throw new BusinessException("The new passwords do not match");
        }
        validatePassword(next);

        ApplicationUser user = currentUser(username);
        String current = form.getCurrentPassword();

        if (current == null || !passwordEncoder.matches(current, user.getPasswordHash())) {
            throw new BusinessException("Your current password is wrong");
        }
        if (next.equals(current)) {
            throw new BusinessException("The new password must be different from the current one");
        }

        user.setPasswordHash(passwordEncoder.encode(next));
        userRepository.save(user);

        // The password itself is never written to the log
        auditService.log(
                username,
                "PASSWORD_CHANGED",
                "User",
                user.getId(),
                username
        );
    }

    @Transactional
    public void resetPassword(String email, String newPassword) {
        validatePassword(newPassword);
        ApplicationUser user = userRepository.findByEmailIgnoreCase(email)
                .or(() -> userRepository.findByCustomerEmailIgnoreCase(email))
                .orElseThrow(() -> new BusinessException("Account not found"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        auditService.log(
                user.getUsername(),
                "PASSWORD_RESET",
                "User",
                user.getId(),
                user.getUsername()
        );
    }

    public void validatePassword(String password) {
        if (password == null || !PASSWORD_RULE.matcher(password).matches()
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(
                    "Password must be 8-72 characters with at least one letter and one number"
            );
        }
    }

    // ---------------------------------------------------------------- helpers

    private ApplicationUser currentUser(String username) {
        return userRepository.findWithCustomerByUsername(username)
                .orElseThrow(() -> new BusinessException("Account not found"));
    }

    private static Customer customerOf(ApplicationUser user) {
        if (user.getCustomer() == null) {
            throw new BusinessException("Your account is not linked to a customer profile");
        }
        return user.getCustomer();
    }

    private static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean sameEmail(String first, String second) {
        return first == null ? second == null : first.equalsIgnoreCase(second);
    }

    private String googleUsername(String email) {
        String localPart = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9._-]", "-");
        if (localPart.length() > 40) {
            localPart = localPart.substring(0, 40);
        }
        if (localPart.length() < 3) {
            localPart = "google";
        }
        String username;
        do {
            username = localPart + "-" + UUID.randomUUID().toString().substring(0, 8);
        } while (userRepository.existsByUsernameIgnoreCase(username));
        return username;
    }
}