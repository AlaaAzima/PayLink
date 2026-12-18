package com.example.paylink.notification.messaging;

import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.service.NotificationService;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ consumer receiving committed {@link PaymentOutcomeEvent} messages and delegating
 * idempotently to {@link NotificationService}.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RabbitPaymentOutcomeConsumer {

    private static final Logger log = LoggerFactory.getLogger(RabbitPaymentOutcomeConsumer.class);

    private final NotificationService notificationService;

    public RabbitPaymentOutcomeConsumer(NotificationService notificationService) {
        this.notificationService = Objects.requireNonNull(
                notificationService, "NotificationService must not be null");
    }

    @RabbitListener(queues = "${paylink.messaging.rabbitmq.notifications-queue:paylink.notifications.payment-outcome.queue}")
    public void onPaymentOutcomeMessage(PaymentOutcomeEvent event) {
        if (event == null) {
            log.warn("Ignoring null PaymentOutcomeEvent received from RabbitMQ");
            return;
        }
        notificationService.handlePaymentOutcome(event);
    }
}
