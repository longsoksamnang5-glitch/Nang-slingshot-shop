package com.example.demo.dto;

import com.example.demo.enums.ProductStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public class ProductForm {

    @NotBlank(message = "Product name is required")
    @Size(max = 150, message = "Name must be at most 150 characters")
    private String name;

    @NotBlank(message = "SKU is required")
    @Size(max = 50, message = "SKU must be at most 50 characters")
    @Pattern(regexp = "^[A-Za-z0-9._-]*$",
            message = "SKU may only contain letters, numbers, dot, dash and underscore")
    private String sku;

    @NotNull(message = "Please choose a category")
    private Long categoryId;

    @Size(max = 2000, message = "Description must be at most 2000 characters")
    private String description;

    @NotNull(message = "Selling price is required")
    @DecimalMin(value = "0.00", message = "Selling price cannot be negative")
    @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
    private BigDecimal sellingPrice;

    @NotNull(message = "Cost price is required")
    @DecimalMin(value = "0.00", message = "Cost price cannot be negative")
    @Digits(integer = 10, fraction = 2, message = "Use at most 2 decimal places")
    private BigDecimal costPrice;

    @NotNull(message = "Minimum stock alert is required")
    @Min(value = 0, message = "Minimum stock cannot be negative")
    private Integer minStockAlert = 5;

    @NotNull(message = "Status is required")
    private ProductStatus status = ProductStatus.ACTIVE;

    private Boolean pinned = false;

    // Display only (filled by the service on the edit page, never bound from the form)
    private String currentImageUrl;
    private int currentStock;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSku() { return sku; }
    public void setSku(String sku) { this.sku = sku; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getSellingPrice() { return sellingPrice; }
    public void setSellingPrice(BigDecimal sellingPrice) { this.sellingPrice = sellingPrice; }
    public BigDecimal getCostPrice() { return costPrice; }
    public void setCostPrice(BigDecimal costPrice) { this.costPrice = costPrice; }
    public Integer getMinStockAlert() { return minStockAlert; }
    public void setMinStockAlert(Integer minStockAlert) { this.minStockAlert = minStockAlert; }
    public ProductStatus getStatus() { return status; }
    public void setStatus(ProductStatus status) { this.status = status; }
    public Boolean getPinned() { return pinned; }
    public void setPinned(Boolean pinned) { this.pinned = pinned; }
    public String getCurrentImageUrl() { return currentImageUrl; }
    public void setCurrentImageUrl(String currentImageUrl) { this.currentImageUrl = currentImageUrl; }
    public int getCurrentStock() { return currentStock; }
    public void setCurrentStock(int currentStock) { this.currentStock = currentStock; }
}