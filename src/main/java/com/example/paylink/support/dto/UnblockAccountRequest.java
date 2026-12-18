package com.example.paylink.support.dto;

import jakarta.validation.constraints.NotBlank;

public record UnblockAccountRequest(
        @NotBlank(message = "reason is required")
        String reason,
        String actorId
) {
}
