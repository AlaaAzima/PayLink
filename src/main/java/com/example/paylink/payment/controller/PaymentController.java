package com.example.paylink.payment.controller;

import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) { this.paymentService = paymentService; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentResponse createPayment(@Valid @RequestBody CreatePaymentRequest request) {
        return paymentService.createPayment(request);
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse getPayment(@PathVariable String paymentId) {
        return paymentService.getPaymentById(paymentId);
    }

    @GetMapping("/reference/{reference}")
    public PaymentResponse getPaymentByReference(@PathVariable String reference) {
        return paymentService.getPaymentByReference(reference);
    }
}
