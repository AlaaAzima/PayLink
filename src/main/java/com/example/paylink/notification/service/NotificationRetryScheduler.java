package com.example.paylink.notification.service;

import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled job polling retryable {@code FAILED} notifications and driving FR-23 retry attempts.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.notifications.retry",
        name = "scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class NotificationRetryScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationRetryScheduler.class);

    private final NotificationService notificationService;

    public NotificationRetryScheduler(NotificationService notificationService) {
        this.notificationService = Objects.requireNonNull(
                notificationService, "NotificationService must not be null");
    }

    @Scheduled(fixedDelayString = "${paylink.notifications.retry.retry-poll-delay:30s}")
    public void pollAndRetry() {
        try {
            notificationService.retryFailedNotifications();
        } catch (RuntimeException ex) {
            log.error("Notification retry scheduler execution failed", ex);
        }
    }
}
