package com.example.paylink.support.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateRefundRequest(
        @NotBlank(message = "customerId is required")
        String customerId,
        @NotBlank(message = "reason is required")
        String reason
) {
}
