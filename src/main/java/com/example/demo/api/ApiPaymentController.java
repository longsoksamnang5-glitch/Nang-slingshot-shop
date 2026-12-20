package com.example.demo.api;

import com.example.demo.dto.PaymentListResponse;
import com.example.demo.enums.PaymentMethod;
import com.example.demo.enums.PaymentStatus;
import com.example.demo.service.PaymentService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class ApiPaymentController {

    private final PaymentService paymentService;

    public ApiPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @GetMapping
    public PaymentListResponse list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) PaymentStatus status,
                                    @RequestParam(required = false) PaymentMethod method,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return paymentService.search(keyword, status, method, page, size);
    }
}
