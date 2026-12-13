package com.example.paylink.AccountsAndWallet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload for registering a new Agent terminal account.
 */
public record RegisterAgentRequest(
        @NotBlank(message = "Terminal ID is required")
        @Size(max = 100, message = "Terminal ID must not exceed 100 characters")
        String terminalId,

        @NotBlank(message = "Merchant tier is required")
        @Size(max = 50, message = "Merchant tier must not exceed 50 characters")
        String merchantTier
) {
}
