package com.example.paylink.notification.template;

import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationChannel;

/**
 * Strategy contract for rendering reusable, channel-specific notification messages.
 */
public interface NotificationTemplateRenderer {

    NotificationMessage render(PaymentOutcomeEvent event, NotificationChannel channel);
}
