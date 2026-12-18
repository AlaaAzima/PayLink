package com.example.paylink.notification.event;

import com.example.paylink.notification.model.NotificationOutcomeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Immutable integration event published inside an active Payment Processing transaction when a
 * payment reaches a definitive outcome ({@code Completed} or {@code Failed}) requiring customer
 * notification.
 */
public record PaymentOutcomeEvent(
        String eventId,
        String paymentId,
        String paymentReference,
        String customerId,
        String billerName,
        BigDecimal totalAmount,
        String currency,
        NotificationOutcomeType outcome,
        String failureReason,
        Instant occurredAt
) {

    public PaymentOutcomeEvent {
        requireNonBlank(eventId, "Event ID must not be blank");
        requireNonBlank(paymentId, "Payment ID must not be blank");
        requireNonBlank(paymentReference, "Payment reference must not be blank");
        requireNonBlank(customerId, "Customer ID must not be blank");
        requireNonBlank(billerName, "Biller name must not be blank");
        Objects.requireNonNull(totalAmount, "Total amount must not be null");
        requireNonBlank(currency, "Currency must not be blank");
        Objects.requireNonNull(outcome, "Outcome type must not be null");
        Objects.requireNonNull(occurredAt, "Occurred timestamp must not be null");
    }

    private static String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
