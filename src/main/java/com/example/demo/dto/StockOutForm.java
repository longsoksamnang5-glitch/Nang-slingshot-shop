package com.example.demo.dto;

import com.example.demo.enums.StockMovementType;
import jakarta.validation.constraints.*;

public class StockOutForm {

    @NotNull(message = "Please choose a product")
    private Long productId;

    @NotNull(message = "Please choose a reason type")
    private StockMovementType type = StockMovementType.STOCK_OUT;

    @NotNull(message = "Quantity is required")
    @Min(value = 1, message = "Quantity must be at least 1")
    @Max(value = 1_000_000, message = "Quantity is too large")
    private Integer quantity;

    @NotBlank(message = "A reason is required")
    @Size(max = 500, message = "Reason must be at most 500 characters")
    private String reason;

    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public StockMovementType getType() { return type; }
    public void setType(StockMovementType type) { this.type = type; }
    public Integer getQuantity() { return quantity; }
    public void setQuantity(Integer quantity) { this.quantity = quantity; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}