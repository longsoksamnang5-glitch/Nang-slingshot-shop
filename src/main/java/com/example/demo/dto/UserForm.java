package com.example.demo.dto;

import com.example.demo.enums.Role;
import jakarta.validation.constraints.*;

public class UserForm {

    @NotBlank(message = "Full name is required")
    @Size(max = 150, message = "Name must be at most 150 characters")
    private String fullName;

    @NotBlank(message = "Username is required")
    @Size(min = 3, max = 50, message = "Username must be 3-50 characters")
    @Pattern(regexp = "^[A-Za-z0-9._-]*$", message = "Use only letters, numbers, dot, dash and underscore")
    private String username;

    @NotNull(message = "Please choose a role")
    private Role role = Role.STAFF;

    @NotBlank(message = "Password is required")
    @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$",
            message = "Password must be 8-72 characters with at least one letter and one number")
    private String password;

    @NotBlank(message = "Please repeat the password")
    private String confirmPassword;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
}