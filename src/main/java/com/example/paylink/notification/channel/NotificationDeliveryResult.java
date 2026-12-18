package com.example.paylink.notification.channel;

/**
 * Result returned by a {@link NotificationChannelSender} delivery attempt.
 */
public record NotificationDeliveryResult(
        boolean delivered,
        String providerMessageId,
        String failureReason
) {

    public static NotificationDeliveryResult success(String providerMessageId) {
        return new NotificationDeliveryResult(true, providerMessageId, null);
    }

    public static NotificationDeliveryResult failure(String failureReason) {
        return new NotificationDeliveryResult(false, null, failureReason);
    }
}
