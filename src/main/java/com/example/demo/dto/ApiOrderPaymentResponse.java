package com.example.demo.dto;

import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;

public record ApiOrderPaymentResponse(PaymentMethod method, PaymentStatus status) {
}
