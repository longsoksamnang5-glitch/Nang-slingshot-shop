package com.example.demo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class ApiEmailRequest {

    @NotBlank
    @Email
    @Size(max = 150)
    private String email;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
