package com.example.paylink.AccountsAndWallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Request payload for an authorized Agent cash deposit top-up into a Customer wallet.
 */
public record AgentCashTopUpRequest(
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Top-up amount must be greater than zero")
        BigDecimal amount,

        @NotBlank(message = "Currency is required")
        @Size(min = 3, max = 3, message = "Currency must be a 3-letter ISO code")
        String currency,

        @NotBlank(message = "Idempotency key is required")
        @Size(max = 100, message = "Idempotency key must not exceed 100 characters")
        String idempotencyKey,

        @Size(max = 255, message = "Notes must not exceed 255 characters")
        String notes
) {
}
