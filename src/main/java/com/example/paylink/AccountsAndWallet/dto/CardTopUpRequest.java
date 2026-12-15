package com.example.paylink.AccountsAndWallet.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Request payload for topping up a Customer wallet using a simulated payment card.
 */
public record CardTopUpRequest(
        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Top-up amount must be greater than zero")
        BigDecimal amount,

        @NotBlank(message = "Currency is required")
        @Size(min = 3, max = 3, message = "Currency must be a 3-letter ISO code")
        String currency,

        @NotBlank(message = "Idempotency key is required")
        @Size(max = 100, message = "Idempotency key must not exceed 100 characters")
        String idempotencyKey,

        @NotBlank(message = "Card token is required")
        @Size(max = 64, message = "Card token must not exceed 64 characters")
        String cardToken,

        @Pattern(regexp = "^[0-9]{4}$", message = "Card last four digits must be 4 digits")
        String cardLastFour,

        Boolean simulateDecline
) {
}
