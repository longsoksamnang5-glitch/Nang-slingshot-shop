package com.example.demo.dto;

import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class SecondHandProductForm {

    @NotBlank(message = "Product name is required")
    @Size(max = 150)
    private String name;
    @NotBlank(message = "SKU is required")
    @Size(max = 50)
    @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "SKU may only contain letters, numbers, dot, dash and underscore")
    private String sku;
    @NotNull(message = "Please choose a category")
    private Long categoryId;
    @Size(max = 2000)
    private String description;
    @NotNull(message = "Selling price is required")
    @DecimalMin(value = "0.00")
    @Digits(integer = 10, fraction = 2)
    private BigDecimal sellingPrice;
    @NotNull(message = "Cost price is required")
    @DecimalMin(value = "0.00")
    @Digits(integer = 10, fraction = 2)
    private BigDecimal costPrice;
    @NotNull(message = "Minimum stock alert is required")
    @Min(0)
    private Integer minStockAlert = 5;
    @NotNull(message = "Product status is required")
    private ProductStatus status = ProductStatus.INACTIVE;

    @NotNull(message = "Condition grade is required")
    private ConditionGrade conditionGrade;
    @Size(max = 1000)
    private String conditionNotes;
    @Size(max = 500)
    private String knownDefects;
    @Size(max = 300)
    private String includedItems;
    @Min(value = 1990, message = "Year bought must be 1990 or later")
    private Integer yearBought;
    @DecimalMin(value = "0.00")
    @Digits(integer = 10, fraction = 2)
    private BigDecimal originalPrice;
    private String currentImageUrl;
    private int currentStock;
    private List<Long> keepImageIds = new ArrayList<>();
    private String coverPhoto;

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
    public ConditionGrade getConditionGrade() { return conditionGrade; }
    public void setConditionGrade(ConditionGrade conditionGrade) { this.conditionGrade = conditionGrade; }
    public String getConditionNotes() { return conditionNotes; }
    public void setConditionNotes(String conditionNotes) { this.conditionNotes = conditionNotes; }
    public String getKnownDefects() { return knownDefects; }
    public void setKnownDefects(String knownDefects) { this.knownDefects = knownDefects; }
    public String getIncludedItems() { return includedItems; }
    public void setIncludedItems(String includedItems) { this.includedItems = includedItems; }
    public Integer getYearBought() { return yearBought; }
    public void setYearBought(Integer yearBought) { this.yearBought = yearBought; }
    public BigDecimal getOriginalPrice() { return originalPrice; }
    public void setOriginalPrice(BigDecimal originalPrice) { this.originalPrice = originalPrice; }
    public String getCurrentImageUrl() { return currentImageUrl; }
    public void setCurrentImageUrl(String currentImageUrl) { this.currentImageUrl = currentImageUrl; }
    public int getCurrentStock() { return currentStock; }
    public void setCurrentStock(int currentStock) { this.currentStock = currentStock; }
    public List<Long> getKeepImageIds() { return keepImageIds; }
    public void setKeepImageIds(List<Long> keepImageIds) {
        this.keepImageIds = keepImageIds == null ? new ArrayList<>() : new ArrayList<>(keepImageIds);
    }
    public String getCoverPhoto() { return coverPhoto; }
    public void setCoverPhoto(String coverPhoto) { this.coverPhoto = coverPhoto; }
}
