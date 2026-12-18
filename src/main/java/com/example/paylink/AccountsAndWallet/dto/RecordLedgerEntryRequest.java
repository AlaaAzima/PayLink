package com.example.paylink.AccountsAndWallet.dto;

import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Request payload for recording an immutable financial event in a wallet's ledger.
 */
public record RecordLedgerEntryRequest(
        @NotBlank(message = "Wallet ID is required")
        String walletId,

        @NotNull(message = "Ledger entry type is required")
        LedgerEntryType entryType,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be at least 0.01")
        BigDecimal amount,

        @NotBlank(message = "Currency is required")
        @Size(min = 3, max = 3, message = "Currency must be a 3-letter ISO code")
        String currency,

        @Size(max = 64, message = "Payment ID must not exceed 64 characters")
        String paymentId,

        @Size(max = 100, message = "Payment reference must not exceed 100 characters")
        String paymentReference,

        @NotBlank(message = "Event reference is required")
        @Size(max = 150, message = "Event reference must not exceed 150 characters")
        String eventReference,

        @Size(max = 255, message = "Description must not exceed 255 characters")
        String description
) {
}
