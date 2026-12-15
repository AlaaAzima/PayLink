package com.example.paylink.notification.template;

/**
 * Rendered notification content produced from a reusable template.
 */
public record NotificationMessage(
        String templateKey,
        String subject,
        String body
) {
}
