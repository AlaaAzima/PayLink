package com.example.paylink.AccountsAndWallet.dto;

import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response representing a wallet's derived balances calculated strictly from ledger entries.
 */
public record WalletBalanceResponse(
        String walletId,
        WalletOwnerType ownerType,
        String ownerId,
        String currency,
        BigDecimal availableBalance,
        BigDecimal heldBalance,
        BigDecimal totalBalance,
        Instant calculatedAt
) {
}
