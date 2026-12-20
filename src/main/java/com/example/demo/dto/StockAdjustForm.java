package com.example.demo.dto;

import jakarta.validation.constraints.*;

public class StockAdjustForm {

    @NotNull(message = "Please choose a product")
    private Long productId;

    @NotNull(message = "Counted quantity is required")
    @Min(value = 0, message = "Quantity cannot be negative")
    @Max(value = 10_000_000, message = "Quantity is too large")
    private Integer newQuantity;

    @NotBlank(message = "A reason is required")
    @Size(max = 500, message = "Reason must be at most 500 characters")
    private String reason;

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public Integer getNewQuantity() { return newQuantity; }
    public void setNewQuantity(Integer newQuantity) { this.newQuantity = newQuantity; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}