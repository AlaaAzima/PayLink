package com.example.paylink.support.dto;

import jakarta.validation.constraints.NotBlank;

public record RefundDecisionRequest(
        String supportId,
        @NotBlank(message = "reason is required")
        String reason
) {
}
