package com.example.demo.config;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Entity.Customer;
import com.example.demo.enums.Role;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.Repository.CustomerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UserSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(UserSeeder.class);

    private final ApplicationUserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.username}") private String adminUsername;
    @Value("${app.admin.password}") private String adminPassword;
    @Value("${app.staff.username}") private String staffUsername;
    @Value("${app.staff.password}") private String staffPassword;
    @Value("${app.customer.username}") private String customerUsername;
    @Value("${app.customer.password}") private String customerPassword;
    @Value("${app.admin.email:}") private String adminEmail;
    @Value("${app.staff.email:}") private String staffEmail;
    @Value("${app.customer.email:}") private String customerEmail;

    public UserSeeder(ApplicationUserRepository userRepository,
                      CustomerRepository customerRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        createUser(adminUsername, adminPassword, "Shop Administrator", Role.ADMIN, null, adminEmail);
        createUser(staffUsername, staffPassword, "Shop Staff", Role.STAFF, null, staffEmail);

        if (userRepository.existsByUsername(customerUsername)) {
            userRepository.findByUsernameIgnoreCase(customerUsername).ifPresent(user -> {
                String normalizedEmail = blankToNull(customerEmail);
                if (user.getEmail() == null && normalizedEmail != null) {
                    user.setEmail(normalizedEmail);
                    userRepository.save(user);
                }
                if (user.getCustomer() != null && user.getCustomer().getEmail() == null
                        && normalizedEmail != null) {
                    user.getCustomer().setEmail(normalizedEmail);
                    customerRepository.save(user.getCustomer());
                }
            });
        } else if (customerPassword == null || customerPassword.isBlank()) {
            logger.warn("Skipping bootstrap customer account because its password environment variable is unset");
        } else {
            Customer customer = new Customer();
            customer.setFullName("Demo Customer");
            customer.setPhone("012000000");
            customer.setEmail(blankToNull(customerEmail));
            customer = customerRepository.save(customer);
            createUser(customerUsername, customerPassword, "Demo Customer", Role.CUSTOMER, customer, customerEmail);
        }
    }

    private void createUser(String username, String rawPassword, String fullName,
                            Role role, Customer customer, String email) {
        if (userRepository.existsByUsername(username)) {
            userRepository.findByUsernameIgnoreCase(username).ifPresent(user -> {
                String normalizedEmail = blankToNull(email);
                if (user.getEmail() == null && normalizedEmail != null) {
                    user.setEmail(normalizedEmail);
                    userRepository.save(user);
                }
            });
            return;
        }
        if (rawPassword == null || rawPassword.isBlank()) {
            logger.warn("Skipping bootstrap account for role {} because its password environment variable is unset",
                    role);
            return;
        }
        ApplicationUser user = new ApplicationUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setFullName(fullName);
        user.setRole(role);
        user.setCustomer(customer);
        user.setEmail(blankToNull(email));
        userRepository.save(user);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}