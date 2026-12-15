package com.example.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.notification.model.Notification;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.model.NotificationStatus;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class NotificationTest {

    @Test
    void shouldRequireInitialAttemptPlusThreeRetriesBeforeMarkingUndelivered() {
        Instant t0 = Instant.parse("2026-12-15T10:00:00Z");
        Duration delay = Duration.ofSeconds(30);
        Notification notification = Notification.createPending(
                "evt-1",
                "pay-1",
                "PAY-REF-1",
                "cust-1",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                NotificationChannel.SMS,
                "mock-sms:cust-1",
                null,
                "Payment completed",
                t0);

        assertEquals(NotificationStatus.PENDING, notification.getStatus());
        assertEquals(0, notification.getDeliveryAttempts());
        assertEquals(0, notification.getRetryCount());

        // Initial delivery attempt fails -> retryCount=0, deliveryAttempts=1 -> FAILED
        notification.recordFailure("Gateway timeout", 3, delay, t0.plusSeconds(1));
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(1, notification.getDeliveryAttempts());
        assertEquals(0, notification.getRetryCount());
        assertEquals(t0.plusSeconds(31), notification.getNextRetryAt());

        // Retry 1 fails -> deliveryAttempts=2, retryCount=1 -> FAILED
        notification.recordFailure("Gateway timeout", 3, delay, t0.plusSeconds(31));
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(2, notification.getDeliveryAttempts());
        assertEquals(1, notification.getRetryCount());

        // Retry 2 fails (3rd total attempt) -> must still be FAILED, NOT UNDELIVERED
        notification.recordFailure("Gateway timeout", 3, delay, t0.plusSeconds(61));
        assertEquals(NotificationStatus.FAILED, notification.getStatus());
        assertEquals(3, notification.getDeliveryAttempts());
        assertEquals(2, notification.getRetryCount());

        // Retry 3 fails (4th total attempt) -> transitions to UNDELIVERED
        notification.recordFailure("Gateway timeout", 3, delay, t0.plusSeconds(91));
        assertEquals(NotificationStatus.UNDELIVERED, notification.getStatus());
        assertEquals(4, notification.getDeliveryAttempts());
        assertEquals(3, notification.getRetryCount());
        assertNull(notification.getNextRetryAt());
        assertTrue(notification.isTerminal());
    }

    @Test
    void shouldRejectUpdatesOnceSentOrUndelivered() {
        Instant now = Instant.parse("2026-12-15T10:00:00Z");
        Notification notification = Notification.createPending(
                "evt-2",
                "pay-2",
                "PAY-REF-2",
                "cust-1",
                NotificationOutcomeType.PAYMENT_FAILED,
                NotificationChannel.PUSH,
                "mock-push:cust-1",
                "Payment Failed",
                "Payment failed",
                now);

        notification.markSent("MOCK-PUSH-1", now.plusSeconds(1));
        assertEquals(NotificationStatus.SENT, notification.getStatus());
        assertEquals(1, notification.getDeliveryAttempts());
        assertEquals(0, notification.getRetryCount());
        assertTrue(notification.isTerminal());

        assertThrows(
                IllegalStateException.class,
                () -> notification.recordFailure(
                        "Should not fail", 3, Duration.ofSeconds(30), now.plusSeconds(5)));
    }
}
