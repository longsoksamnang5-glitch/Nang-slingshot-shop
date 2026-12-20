package com.example.demo.Entity;

import com.example.demo.enums.ConditionGrade;
import com.example.demo.enums.ListingType;
import com.example.demo.enums.SaleMode;
import jakarta.persistence.*;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.Check;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "product_listing_details",
        indexes = {
                @Index(name = "idx_listing_type_mode", columnList = "listing_type,sale_mode")
        })
@Check(constraints = "original_price is null or original_price >= 0")
public class ProductListingDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_type", nullable = false, length = 20)
    private ListingType listingType = ListingType.NEW;

    @Enumerated(EnumType.STRING)
    @Column(name = "sale_mode", nullable = false, length = 20)
    private SaleMode saleMode = SaleMode.FIXED_PRICE;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition_grade", length = 20)
    private ConditionGrade conditionGrade;

    @Size(max = 1000)
    @Column(name = "condition_notes", length = 1000)
    private String conditionNotes;

    @Size(max = 500)
    @Column(name = "known_defects", length = 500)
    private String knownDefects;

    @Size(max = 300)
    @Column(name = "included_items", length = 300)
    private String includedItems;

    @Min(value = 1990, message = "Year bought must be 1990 or later")
    @Column(name = "year_bought")
    private Integer yearBought;

    @DecimalMin(value = "0.00", message = "Original price cannot be negative")
    @Column(name = "original_price", precision = 12, scale = 2)
    private BigDecimal originalPrice;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public ListingType getListingType() { return listingType; }
    public void setListingType(ListingType listingType) { this.listingType = listingType; }
    public SaleMode getSaleMode() { return saleMode; }
    public void setSaleMode(SaleMode saleMode) { this.saleMode = saleMode; }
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
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
