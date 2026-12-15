package com.example.paylink.notification.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

/**
 * Persistent notification record tracking delivery state, attempt counts, and retry scheduling
 * for an individual payment outcome and channel.
 *
 * <p>Attempt semantics (FR-23): {@code deliveryAttempts} counts total delivery executions (1
 * initial attempt + up to 3 retries = max 4 total attempts), while {@code retryCount} counts only
 * retries after the initial attempt (0..3). Only after the initial attempt and all 3 retries fail
 * does status transition to {@link NotificationStatus#UNDELIVERED}.
 */
@Entity
@Table(
        name = "notifications",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_notification_payment_channel_outcome",
                    columnNames = {"payment_id", "channel", "outcome"})
        },
        indexes = {
            @Index(name = "idx_notifications_status_retry", columnList = "status, next_retry_at"),
            @Index(name = "idx_notifications_customer", columnList = "customer_id, created_at")
        }
)
public class Notification implements Persistable<String> {

    private static final int MAX_ERROR_LENGTH = 255;

    @Id
    @Column(name = "notification_id", nullable = false, updatable = false, length = 36)
    private String notificationId;

    @Column(name = "event_id", nullable = false, updatable = false, length = 64)
    private String eventId;

    @Column(name = "payment_id", nullable = false, updatable = false, length = 64)
    private String paymentId;

    @Column(name = "payment_reference", nullable = false, updatable = false, length = 100)
    private String paymentReference;

    @Column(name = "customer_id", nullable = false, updatable = false, length = 36)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, updatable = false, length = 30)
    private NotificationOutcomeType outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, updatable = false, length = 20)
    private NotificationChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NotificationStatus status;

    @Column(name = "recipient", nullable = false, length = 150)
    private String recipient;

    @Column(name = "subject", length = 200)
    private String subject;

    @Column(name = "message_body", nullable = false, length = 1000)
    private String messageBody;

    @Column(name = "delivery_attempts", nullable = false)
    private int deliveryAttempts;

    @Column(name = "retry_count", nullable = false)
    private int retryCount;

    @Column(name = "message_reference", length = 150)
    private String messageReference;

    @Column(name = "last_error", length = 255)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "last_attempt_at")
    private Instant lastAttemptAt;

    @Column(name = "next_retry_at")
    private Instant nextRetryAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Transient
    private boolean persisted;

    protected Notification() {
        // Required by JPA
    }

    private Notification(
            String eventId,
            String paymentId,
            String paymentReference,
            String customerId,
            NotificationOutcomeType outcome,
            NotificationChannel channel,
            String recipient,
            String subject,
            String messageBody,
            Instant createdAt) {
        this.notificationId = UUID.randomUUID().toString();
        this.eventId = requireNonBlank(eventId, "Event ID must not be blank");
        this.paymentId = requireNonBlank(paymentId, "Payment ID must not be blank");
        this.paymentReference = requireNonBlank(
                paymentReference, "Payment reference must not be blank");
        this.customerId = requireNonBlank(customerId, "Customer ID must not be blank");
        this.outcome = Objects.requireNonNull(outcome, "Outcome must not be null");
        this.channel = Objects.requireNonNull(channel, "Channel must not be null");
        this.recipient = requireNonBlank(recipient, "Recipient must not be blank");
        this.subject = trimToLength(subject, 200);
        this.messageBody = trimToLength(
                requireNonBlank(messageBody, "Message body must not be blank"), 1000);
        this.status = NotificationStatus.PENDING;
        this.deliveryAttempts = 0;
        this.retryCount = 0;
        this.createdAt = Objects.requireNonNull(createdAt, "Created timestamp must not be null");
        this.updatedAt = createdAt;
    }

    /**
     * Creates a new {@link NotificationStatus#PENDING} notification record ready for initial
     * delivery.
     */
    public static Notification createPending(
            String eventId,
            String paymentId,
            String paymentReference,
            String customerId,
            NotificationOutcomeType outcome,
            NotificationChannel channel,
            String recipient,
            String subject,
            String messageBody,
            Instant createdAt) {
        return new Notification(
                eventId,
                paymentId,
                paymentReference,
                customerId,
                outcome,
                channel,
                recipient,
                subject,
                messageBody,
                createdAt);
    }

    /**
     * Records a successful delivery attempt and transitions the notification to
     * {@link NotificationStatus#SENT}.
     */
    public void markSent(String messageReference, Instant attemptedAt) {
        Objects.requireNonNull(attemptedAt, "Attempt timestamp must not be null");
        ensureNotTerminal();
        this.deliveryAttempts += 1;
        this.retryCount = Math.max(0, this.deliveryAttempts - 1);
        this.status = NotificationStatus.SENT;
        this.messageReference = trimToLength(messageReference, 150);
        this.lastError = null;
        this.lastAttemptAt = attemptedAt;
        this.nextRetryAt = null;
        this.sentAt = attemptedAt;
        this.updatedAt = attemptedAt;
    }

    /**
     * Records a failed delivery attempt. Transitions to {@link NotificationStatus#FAILED} while
     * retries remain ({@code retryCount < maxRetries}), or to
     * {@link NotificationStatus#UNDELIVERED} once the initial attempt and all {@code maxRetries}
     * retries have failed.
     */
    public void recordFailure(
            String errorReason, int maxRetries, Duration retryDelay, Instant attemptedAt) {
        Objects.requireNonNull(attemptedAt, "Attempt timestamp must not be null");
        Objects.requireNonNull(retryDelay, "Retry delay must not be null");
        if (maxRetries < 0) {
            throw new IllegalArgumentException("maxRetries must not be negative");
        }
        ensureNotTerminal();
        this.deliveryAttempts += 1;
        this.retryCount = Math.max(0, this.deliveryAttempts - 1);
        this.lastError = sanitizeError(errorReason);
        this.lastAttemptAt = attemptedAt;
        this.updatedAt = attemptedAt;

        if (this.retryCount >= maxRetries) {
            this.status = NotificationStatus.UNDELIVERED;
            this.nextRetryAt = null;
        } else {
            this.status = NotificationStatus.FAILED;
            this.nextRetryAt = attemptedAt.plus(retryDelay);
        }
    }

    public boolean isTerminal() {
        return this.status == NotificationStatus.SENT
                || this.status == NotificationStatus.UNDELIVERED;
    }

    private void ensureNotTerminal() {
        if (isTerminal()) {
            throw new IllegalStateException(
                    "Cannot update notification in terminal status: " + this.status);
        }
    }

    public String getNotificationId() {
        return notificationId;
    }

    public String getEventId() {
        return eventId;
    }

    public String getPaymentId() {
        return paymentId;
    }

    public String getPaymentReference() {
        return paymentReference;
    }

    public String getCustomerId() {
        return customerId;
    }

    public NotificationOutcomeType getOutcome() {
        return outcome;
    }

    public NotificationChannel getChannel() {
        return channel;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getSubject() {
        return subject;
    }

    public String getMessageBody() {
        return messageBody;
    }

    public int getDeliveryAttempts() {
        return deliveryAttempts;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public String getMessageReference() {
        return messageReference;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getLastAttemptAt() {
        return lastAttemptAt;
    }

    public Instant getNextRetryAt() {
        return nextRetryAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    @PostPersist
    @PostLoad
    void markPersisted() {
        this.persisted = true;
    }

    @Override
    public String getId() {
        return notificationId;
    }

    @Override
    public boolean isNew() {
        return !persisted;
    }

    private static String requireNonBlank(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private static String trimToLength(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLength ? trimmed : trimmed.substring(0, maxLength);
    }

    private static String sanitizeError(String errorReason) {
        if (errorReason == null || errorReason.isBlank()) {
            return "Delivery failed";
        }
        String singleLine = errorReason.replace('\r', ' ').replace('\n', ' ').trim();
        return singleLine.length() <= MAX_ERROR_LENGTH
                ? singleLine
                : singleLine.substring(0, MAX_ERROR_LENGTH);
    }
}
