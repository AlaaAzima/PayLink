package com.example.paylink.notification.channel;

import com.example.paylink.notification.config.NotificationProperties;
import com.example.paylink.notification.model.NotificationChannel;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Local mock Email channel sender active when {@code paylink.notifications.providers.mode=mock}.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.notifications.providers",
        name = "mode",
        havingValue = "mock",
        matchIfMissing = true)
public class MockEmailNotificationSender extends AbstractMockNotificationSender {

    private final NotificationProperties properties;

    public MockEmailNotificationSender(NotificationProperties properties) {
        this.properties = Objects.requireNonNull(
                properties, "NotificationProperties must not be null");
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    protected String providerMetadata() {
        return "from=" + properties.getProviders().getEmailFromAddress();
    }
}
