package com.example.demo.dto;

import com.example.demo.enums.Role;

import java.time.LocalDateTime;

public record UserListItem(Long id, String username, String fullName, Role role,
                           boolean enabled, LocalDateTime createdAt, boolean current) {
}