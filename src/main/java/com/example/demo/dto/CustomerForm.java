package com.example.demo.dto;

import jakarta.validation.constraints.*;

public class CustomerForm {

    @NotBlank(message = "Full name is required")
    @Size(max = 150, message = "Name must be at most 150 characters")
    private String fullName;

    @NotBlank(message = "Phone is required")
    @Size(max = 30, message = "Phone must be at most 30 characters")
    @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "Enter a valid phone number")
    private String phone;

    @Email(message = "Enter a valid email address")
    @Size(max = 150, message = "Email must be at most 150 characters")
    private String email;

    @Size(max = 500, message = "Address must be at most 500 characters")
    private String address;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}