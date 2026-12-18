package com.example.paylink.BillerIntegration.dto;

public record BillerPaymentResponse(
        String paymentReference,
        String billerReference,
        BillerOutcome outcome,
        String message,
        boolean finalResult) {
}
