package com.example.paylink.payment.dto.response;

import com.example.paylink.payment.enums.PaymentStatus;
import java.time.LocalDateTime;

/**
 * One entry of a payment's state history: who changed the state, why and when (FR-20, FR-25).
 * {@code fromState} is null only for the initial creation entry.
 */
public record PaymentTransitionResponse(
        String transitionId,
        PaymentStatus fromState,
        PaymentStatus toState,
        String reason,
        String actorId,
        LocalDateTime occurredAt
) {
}
