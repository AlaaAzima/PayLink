package com.example.paylink.notification.dto;

import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.model.NotificationStatus;
import java.time.Instant;

/**
 * Public read projection of a persisted notification and its delivery/retry metadata.
 */
public record NotificationResponse(
        String notificationId,
        String eventId,
        String paymentId,
        String paymentReference,
        String customerId,
        NotificationOutcomeType outcome,
        NotificationChannel channel,
        NotificationStatus status,
        int deliveryAttempts,
        int retryCount,
        String messageReference,
        String lastError,
        Instant createdAt,
        Instant updatedAt,
        Instant lastAttemptAt,
        Instant nextRetryAt,
        Instant sentAt
) {
}
