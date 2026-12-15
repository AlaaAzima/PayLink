package com.example.paylink.notification.channel;

import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.model.NotificationChannel;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local mock Push channel sender active when {@code paylink.notifications.providers.mode=mock}.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.notifications.providers",
        name = "mode",
        havingValue = "mock",
        matchIfMissing = true)
public class MockPushNotificationSender extends AbstractMockNotificationSender {

    private final NotificationProperties properties;

    public MockPushNotificationSender(NotificationProperties properties) {
        this.properties = Objects.requireNonNull(
                properties, "NotificationProperties must not be null");
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.PUSH;
    }

    @Override
    protected String providerMetadata() {
        return "pushAppId=" + properties.getProviders().getPushAppId();
    }
}
