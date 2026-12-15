package com.example.paylink.notification.channel;

import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.model.NotificationChannel;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local mock SMS channel sender active when {@code paylink.notifications.providers.mode=mock}.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.notifications.providers",
        name = "mode",
        havingValue = "mock",
        matchIfMissing = true)
public class MockSmsNotificationSender extends AbstractMockNotificationSender {

    private final NotificationProperties properties;

    public MockSmsNotificationSender(NotificationProperties properties) {
        this.properties = Objects.requireNonNull(
                properties, "NotificationProperties must not be null");
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.SMS;
    }

    @Override
    protected String providerMetadata() {
        return "smsSenderId=" + properties.getProviders().getSmsSenderId();
    }
}
