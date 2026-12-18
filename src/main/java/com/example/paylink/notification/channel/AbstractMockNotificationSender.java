package com.example.paylink.notification.channel;

import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared base implementation for local mock channel senders simulating non-real external delivery
 * without logging sensitive customer contact details or credentials.
 */
abstract class AbstractMockNotificationSender implements NotificationChannelSender {

    private final Logger log = LoggerFactory.getLogger(getClass());

    @Override
    public NotificationDeliveryResult send(NotificationDispatchCommand command) {
        Objects.requireNonNull(command, "NotificationDispatchCommand must not be null");
        if (command.channel() != channel()) {
            return NotificationDeliveryResult.failure(
                    "Channel mismatch for sender " + channel());
        }
        if (command.recipient() == null || command.recipient().isBlank()) {
            return NotificationDeliveryResult.failure("Recipient must not be blank");
        }
        if (command.body() == null || command.body().isBlank()) {
            return NotificationDeliveryResult.failure("Notification message body must not be blank");
        }

        String mockMessageId = "MOCK-" + channel().name() + "-" + UUID.randomUUID();
        log.info("Simulated local {} dispatch (mock provider, no real external delivery): "
                        + "notificationId={}, senderMeta={}, correlationReference={}",
                channel(),
                command.notificationId(),
                providerMetadata(),
                command.correlationReference());
        return NotificationDeliveryResult.success(mockMessageId);
    }

    protected abstract String providerMetadata();
}
