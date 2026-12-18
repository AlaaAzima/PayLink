package com.example.paylink.BillerIntegration.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.Map;

public record BillerPaymentRequest(
        @NotBlank String billerId,
        @NotBlank String serviceId,
        @NotBlank String paymentReference,
        @NotNull @Positive BigDecimal amount,
        Map<String, String> inputFields) {
}
