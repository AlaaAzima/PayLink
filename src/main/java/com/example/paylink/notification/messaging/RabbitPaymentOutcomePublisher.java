package com.example.paylink.notification.messaging;

import com.example.paylink.messaging.MessagingProperties;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Post-commit broker relay forwarding committed {@link PaymentOutcomeEvent} instances from
 * Payment Processing to the RabbitMQ {@code paylink.events} exchange.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RabbitPaymentOutcomePublisher {

    private static final Logger log = LoggerFactory.getLogger(RabbitPaymentOutcomePublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final MessagingProperties properties;

    public RabbitPaymentOutcomePublisher(
            RabbitTemplate rabbitTemplate,
            MessagingProperties properties) {
        this.rabbitTemplate = Objects.requireNonNull(
                rabbitTemplate, "RabbitTemplate must not be null");
        this.properties = Objects.requireNonNull(
                properties, "MessagingProperties must not be null");
    }

    @TransactionalEventListener(
            phase = TransactionPhase.AFTER_COMMIT,
            fallbackExecution = false)
    public void publishAfterCommit(PaymentOutcomeEvent event) {
        if (event == null) {
            return;
        }
        try {
            rabbitTemplate.convertAndSend(
                    properties.getExchange(),
                    properties.getNotificationsRoutingKey(),
                    event,
                    message -> {
                        message.getMessageProperties().setMessageId(event.eventId());
                        message.getMessageProperties().setCorrelationId(event.paymentReference());
                        return message;
                    });
        } catch (RuntimeException ex) {
            // Broker unavailability must never fail or roll back a committed payment (Hard Case #5).
            log.error("Failed to publish PaymentOutcomeEvent to RabbitMQ for paymentId={}",
                    event.paymentId(), ex);
        }
    }
}
