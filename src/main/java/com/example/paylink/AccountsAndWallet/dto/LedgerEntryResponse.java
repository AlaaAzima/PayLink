package com.example.paylink.AccountsAndWallet.dto;

import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response representation of an immutable ledger entry.
 */
public record LedgerEntryResponse(
        String entryId,
        String walletId,
        LedgerEntryType entryType,
        BigDecimal amount,
        String currency,
        String paymentId,
        String paymentReference,
        String eventReference,
        String description,
        Instant occurredAt
) {
}
