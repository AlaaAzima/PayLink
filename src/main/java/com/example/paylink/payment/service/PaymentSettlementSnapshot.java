package com.example.paylink.payment.service;

import com.example.paylink.payment.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Read-only payment projection for settlement comparison. Deliberately exposes only the fields
 * a settlement file can be matched against.
 */
public record PaymentSettlementSnapshot(
        String reference,
        String billerReference,
        String billerId,
        BigDecimal principalAmount,
        String currency,
        PaymentStatus status,
        LocalDateTime createdAt
) {
    public PaymentSettlementSnapshot(
            String reference,
            String billerId,
            BigDecimal principalAmount,
            String currency,
            PaymentStatus status,
            LocalDateTime createdAt) {
        this(reference, null, billerId, principalAmount, currency, status, createdAt);
    }
}
