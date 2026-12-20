package com.example.demo.dto;

import com.example.demo.enums.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class UserEditForm {

    @NotBlank(message = "Full name is required")
    @Size(max = 150, message = "Name must be at most 150 characters")
    private String fullName;

    @NotNull(message = "Please choose a role")
    private Role role;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
}