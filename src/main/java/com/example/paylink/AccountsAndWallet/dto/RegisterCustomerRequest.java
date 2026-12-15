package com.example.paylink.AccountsAndWallet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for registering a new Customer account.
 */
public record RegisterCustomerRequest(
        @NotBlank(message = "Customer identifier is required")
        @Size(max = 100, message = "Customer identifier must not exceed 100 characters")
        String identifier
) {
}
