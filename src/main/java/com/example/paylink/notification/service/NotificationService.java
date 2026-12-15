package com.example.paylink.notification.service;

import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import java.util.List;

/**
 * Public orchestration contract for handling payment outcome events, retrying failed notifications,
 * and querying notification delivery history.
 */
public interface NotificationService {

    /**
     * Records idempotent notification tasks for required channels on a definitive payment outcome
     * and dispatches initial delivery attempts.
     */
    void handlePaymentOutcome(PaymentOutcomeEvent event);

    /**
     * Re-attempts delivery for retryable failed notifications up to the configured retry limit,
     * marking exhausted records as {@code UNDELIVERED}.
     */
    void retryFailedNotifications();

    /**
     * Returns persisted notification records for a payment ordered chronologically.
     */
    List<NotificationResponse> getNotificationsByPaymentId(String paymentId);

    /**
     * Returns persisted notification records for a customer ordered newest first.
     */
    List<NotificationResponse> getNotificationsByCustomerId(String customerId);
}
