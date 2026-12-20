package com.example.demo.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public class SettingsForm {

    @NotBlank(message = "Shop name is required")
    @Size(max = 100, message = "Name must be at most 100 characters")
    private String shopName;

    @NotBlank(message = "Facebook link is required")
    @Size(max = 300, message = "Link is too long")
    @Pattern(regexp = "^https?://\\S+$", message = "Enter a full link starting with https://")
    private String facebookUrl;

    @NotBlank(message = "Telegram link is required")
    @Size(max = 300, message = "Link is too long")
    @Pattern(regexp = "^https?://\\S+$", message = "Enter a full link starting with https://")
    private String telegramUrl;

    @Size(max = 30, message = "Phone must be at most 30 characters")
    @Pattern(regexp = "^[0-9+()\\-\\s]*$", message = "Enter a valid phone number")
    private String phone;

    @Email(message = "Enter a valid email address")
    @Size(max = 150, message = "Email must be at most 150 characters")
    private String email;

    @Size(max = 500, message = "Address must be at most 500 characters")
    private String address;

    @Size(max = 1000, message = "Instructions must be at most 1000 characters")
    private String paymentInstructions;

    @NotNull(message = "Shipping fee is required")
    @DecimalMin(value = "0.00", message = "Shipping fee cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Use at most 2 decimal places")
    private BigDecimal shippingFee;

    @NotNull(message = "Free shipping amount is required (use 0 for never)")
    @DecimalMin(value = "0.00", message = "Amount cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Use at most 2 decimal places")
    private BigDecimal freeShippingOver;

    public String getShopName() { return shopName; }
    public void setShopName(String shopName) { this.shopName = shopName; }
    public String getFacebookUrl() { return facebookUrl; }
    public void setFacebookUrl(String facebookUrl) { this.facebookUrl = facebookUrl; }
    public String getTelegramUrl() { return telegramUrl; }
    public void setTelegramUrl(String telegramUrl) { this.telegramUrl = telegramUrl; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPaymentInstructions() { return paymentInstructions; }
    public void setPaymentInstructions(String paymentInstructions) { this.paymentInstructions = paymentInstructions; }
    public BigDecimal getShippingFee() { return shippingFee; }
    public void setShippingFee(BigDecimal shippingFee) { this.shippingFee = shippingFee; }
    public BigDecimal getFreeShippingOver() { return freeShippingOver; }
    public void setFreeShippingOver(BigDecimal freeShippingOver) { this.freeShippingOver = freeShippingOver; }
}