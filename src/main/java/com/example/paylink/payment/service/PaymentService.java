package com.example.paylink.payment.service;

import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;

public interface PaymentService {
    PaymentResponse createPayment(CreatePaymentRequest request);
    PaymentResponse getPaymentById(String paymentId);
    PaymentResponse getPaymentByReference(String reference);
}
