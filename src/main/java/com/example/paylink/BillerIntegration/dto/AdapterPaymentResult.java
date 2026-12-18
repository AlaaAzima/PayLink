package com.example.paylink.BillerIntegration.dto;

public record AdapterPaymentResult(
        String billerReference,
        BillerOutcome outcome,
        String message) {
}
