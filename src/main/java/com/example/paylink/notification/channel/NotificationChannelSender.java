package com.example.paylink.notification.channel;

import com.example.paylink.notification.model.NotificationChannel;

/**
 * Replaceable provider port for sending a single notification over a specific channel.
 */
public interface NotificationChannelSender {

    NotificationChannel channel();

    NotificationDeliveryResult send(NotificationDispatchCommand command);
}
