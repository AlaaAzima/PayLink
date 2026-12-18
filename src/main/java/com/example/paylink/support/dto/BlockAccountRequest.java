package com.example.paylink.support.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public record BlockAccountRequest(
        @NotBlank(message = "reason is required")
        String reason,
        Instant blockedUntil,
        String actorId
) {
}
