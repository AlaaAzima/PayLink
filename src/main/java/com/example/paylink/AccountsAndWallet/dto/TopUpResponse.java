package com.example.paylink.AccountsAndWallet.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Response returned after a successful simulated card or agent cash wallet top-up.
 */
public record TopUpResponse(
        String entryId,
        String walletId,
        String customerId,
        String channel,
        String agentId,
        BigDecimal amount,
        String currency,
        BigDecimal availableBalance,
        BigDecimal heldBalance,
        BigDecimal totalBalance,
        String eventReference,
        Instant occurredAt
) {
}
