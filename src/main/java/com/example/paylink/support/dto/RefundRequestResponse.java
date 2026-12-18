package com.example.paylink.support.dto;

import com.example.paylink.support.model.RefundRequestStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record RefundRequestResponse(
        String refundRequestId,
        String paymentId,
        String paymentReference,
        String customerId,
        BigDecimal amount,
        String reason,
        RefundRequestStatus status,
        String approvedBySupportId,
        String decisionReason,
        Instant requestedAt,
        Instant decidedAt
) {
}
