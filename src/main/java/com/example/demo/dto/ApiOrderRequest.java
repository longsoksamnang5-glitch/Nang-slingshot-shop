package com.example.demo.dto;

import com.example.demo.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;

public class ApiOrderRequest {
    private List<@Valid ApiOrderItemRequest> items;

    @NotNull(message = "Payment method is required")
    private PaymentMethod paymentMethod;

    @Size(max = 500, message = "Shipping address must be at most 500 characters")
    private String shippingAddress;

    @Size(max = 30, message = "Contact phone must be at most 30 characters")
    private String contactPhone;

    @Size(max = 500, message = "Note must be at most 500 characters")
    private String note;

    @jakarta.validation.constraints.DecimalMin(value = "-90.0", message = "Latitude must be valid")
    @jakarta.validation.constraints.DecimalMax(value = "90.0", message = "Latitude must be valid")
    private BigDecimal latitude;

    @jakarta.validation.constraints.DecimalMin(value = "-180.0", message = "Longitude must be valid")
    @jakarta.validation.constraints.DecimalMax(value = "180.0", message = "Longitude must be valid")
    private BigDecimal longitude;

    private Long customerId;

    public List<ApiOrderItemRequest> getItems() { return items; }
    public void setItems(List<ApiOrderItemRequest> items) { this.items = items; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getShippingAddress() { return shippingAddress; }
    public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
}
