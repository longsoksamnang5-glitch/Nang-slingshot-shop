package com.example.demo.service;

import com.example.demo.Entity.ApplicationUser;
import com.example.demo.Repository.ApplicationUserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final ApplicationUserRepository userRepository;

    public CustomUserDetailsService(ApplicationUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String identifier) throws UsernameNotFoundException {
        String value = identifier == null ? "" : identifier.trim();
        ApplicationUser user;
        if (value.contains("@")) {
            user = userRepository.findByEmailIgnoreCase(value)
                    .or(() -> userRepository.findByCustomerEmailIgnoreCase(value))
                    .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        } else {
            user = userRepository.findByUsernameIgnoreCase(value)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
        }

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPasswordHash())
                .roles(user.getRole().name())   // adds the ROLE_ prefix automatically
                .disabled(!user.isEnabled() || !user.isEmailVerified())
                .build();
    }
}