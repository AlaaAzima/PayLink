package com.example.paylink.notification.channel;

import com.example.paylink.notification.model.NotificationChannel;

/**
 * Immutable dispatch command passed from notification orchestration to a channel sender.
 */
public record NotificationDispatchCommand(
        String notificationId,
        String recipient,
        NotificationChannel channel,
        String subject,
        String body,
        String correlationReference
) {
}
