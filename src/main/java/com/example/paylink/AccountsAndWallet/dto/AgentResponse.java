package com.example.paylink.AccountsAndWallet.dto;

import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import java.time.Instant;

/**
 * Response representation of an Agent account and its linked EGP wallet foundation.
 */
public record AgentResponse(
        String agentId,
        String terminalId,
        AccountStatus accountStatus,
        Instant blockedUntil,
        String merchantTier,
        String walletId,
        String walletCurrency,
        Instant createdAt
) {
}
