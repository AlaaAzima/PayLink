package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.ReconciliationCompleted;
import com.example.paylink.Reconciliation.ReconciliationEventPublisher;
import com.example.paylink.messaging.MessagingProperties;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * RabbitMQ-backed {@link ReconciliationEventPublisher} publishing {@link ReconciliationCompleted}
 * events after database commit when transaction synchronization is active.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RabbitReconciliationEventPublisher implements ReconciliationEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(RabbitReconciliationEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final MessagingProperties properties;

    public RabbitReconciliationEventPublisher(
            RabbitTemplate rabbitTemplate,
            MessagingProperties properties) {
        this.rabbitTemplate = Objects.requireNonNull(
                rabbitTemplate, "RabbitTemplate must not be null");
        this.properties = Objects.requireNonNull(
                properties, "MessagingProperties must not be null");
    }

    @Override
    public void publish(ReconciliationCompleted event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            sendToBroker(event);
                        }
                    });
        } else {
            sendToBroker(event);
        }
    }

    private void sendToBroker(ReconciliationCompleted event) {
        String messageId = event.billerId() + ":" + event.day();
        try {
            rabbitTemplate.convertAndSend(
                    properties.getExchange(),
                    properties.getReconciliationRoutingKey(),
                    event,
                    message -> {
                        message.getMessageProperties().setMessageId(messageId);
                        return message;
                    });
        } catch (RuntimeException ex) {
            log.error("Failed to publish ReconciliationCompleted event for biller={}, day={}",
                    event.billerId(), event.day(), ex);
        }
    }
}
