package com.example.paylink.AccountsAndWallet.dto;

import java.time.Instant;

/**
 * Minimal summary of an initialized Wallet linked to a Customer or Agent.
 */
public record WalletSummaryResponse(
        String walletId,
        String ownerType,
        String ownerId,
        String currency,
        Instant createdAt
) {
}
