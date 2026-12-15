package com.example.paylink.AccountsAndWallet.dto;

import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response representation of a Customer account and its linked EGP wallet foundation.
 */
public record CustomerResponse(
        String customerId,
        String identifier,
        AccountStatus accountStatus,
        Instant blockedUntil,
        String blockReason,
        VerificationTier verificationTier,
        BigDecimal dailyPaymentLimit,
        String walletId,
        String walletCurrency,
        Instant createdAt
) {
}
