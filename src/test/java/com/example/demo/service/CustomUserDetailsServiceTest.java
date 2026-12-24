package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import com.example.demo.enums.Role;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomUserDetailsServiceTest {

    @Test
    void unverifiedEmailDoesNotDisableAnEnabledAccount() {
        ApplicationUserRepository repository = mock(ApplicationUserRepository.class);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("new-user");
        user.setPasswordHash(new BCryptPasswordEncoder().encode("Password123"));
        user.setRole(Role.CUSTOMER);
        user.setEnabled(true);
        user.setEmailVerified(false);
        when(repository.findByUsernameIgnoreCase("new-user")).thenReturn(Optional.of(user));

        UserDetails details = new CustomUserDetailsService(repository).loadUserByUsername("new-user");

        assertTrue(details.isEnabled());
    }

    @Test
    void disabledAccountRemainsBlockedRegardlessOfEmailVerification() {
        ApplicationUserRepository repository = mock(ApplicationUserRepository.class);
        ApplicationUser user = new ApplicationUser();
        user.setUsername("disabled-user");
        user.setPasswordHash(new BCryptPasswordEncoder().encode("Password123"));
        user.setRole(Role.CUSTOMER);
        user.setEnabled(false);
        user.setEmailVerified(false);
        when(repository.findByUsernameIgnoreCase("disabled-user")).thenReturn(Optional.of(user));

        assertFalse(new CustomUserDetailsService(repository)
                .loadUserByUsername("disabled-user").isEnabled());
    }
}
