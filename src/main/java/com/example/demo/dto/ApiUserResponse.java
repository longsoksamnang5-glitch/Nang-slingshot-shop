package com.example.demo.dto;

import com.example.demo.enums.Role;

public record ApiUserResponse(Long id, String username, String fullName, Role role) {
}
