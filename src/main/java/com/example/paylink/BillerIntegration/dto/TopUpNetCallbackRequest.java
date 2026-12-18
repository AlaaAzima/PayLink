package com.example.paylink.BillerIntegration.dto;

import jakarta.validation.constraints.NotBlank;

public record TopUpNetCallbackRequest(
        @NotBlank String eventId,
        @NotBlank String paymentReference,
        @NotBlank String status,
        String reason) {
}
