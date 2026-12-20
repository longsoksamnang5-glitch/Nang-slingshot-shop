package com.example.demo.dto;

import com.example.demo.enums.PaymentMethod;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class OrderForm {

    /** Existing customer. When empty, the new customer fields below are used. */
    private Long customerId;

    @Size(max = 150, message = "Name must be at most 150 characters")
    private String newCustomerName;

    @Size(max = 30, message = "Phone must be at most 30 characters")
    private String newCustomerPhone;

    @NotNull(message = "Please choose a payment method")
    private PaymentMethod paymentMethod = PaymentMethod.CASH_ON_DELIVERY;

    @NotNull(message = "Shipping fee is required")
    @DecimalMin(value = "0.00", message = "Shipping fee cannot be negative")
    @Digits(integer = 8, fraction = 2, message = "Use at most 2 decimal places")
    private BigDecimal shippingFee = BigDecimal.ZERO;

    @Size(max = 500, message = "Address must be at most 500 characters")
    private String shippingAddress;

    @Size(max = 30, message = "Phone must be at most 30 characters")
    private String contactPhone;

    @Size(max = 500, message = "Note must be at most 500 characters")
    private String note;

    private List<OrderLineForm> lines = new ArrayList<>();

    public OrderForm() {
        lines.add(new OrderLineForm());   // the page starts with one empty row
    }

    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public String getNewCustomerName() { return newCustomerName; }
    public void setNewCustomerName(String newCustomerName) { this.newCustomerName = newCustomerName; }
    public String getNewCustomerPhone() { return newCustomerPhone; }
    public void setNewCustomerPhone(String newCustomerPhone) { this.newCustomerPhone = newCustomerPhone; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
    public BigDecimal getShippingFee() { return shippingFee; }
    public void setShippingFee(BigDecimal shippingFee) { this.shippingFee = shippingFee; }
    public String getShippingAddress() { return shippingAddress; }
    public void setShippingAddress(String shippingAddress) { this.shippingAddress = shippingAddress; }
    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public List<OrderLineForm> getLines() { return lines; }
    public void setLines(List<OrderLineForm> lines) { this.lines = lines; }
}