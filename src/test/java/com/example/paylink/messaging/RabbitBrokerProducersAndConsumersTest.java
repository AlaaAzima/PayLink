package com.example.paylink.messaging;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.example.paylink.Reconciliation.ReconciliationCompleted;
import com.example.paylink.Reconciliation.ReconciliationEventLogger;
import com.example.paylink.Reconciliation.integration.RabbitReconciliationEventConsumer;
import com.example.paylink.Reconciliation.integration.RabbitReconciliationEventPublisher;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.messaging.RabbitPaymentOutcomeConsumer;
import com.example.paylink.notification.messaging.RabbitPaymentOutcomePublisher;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.notification.service.NotificationService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class RabbitBrokerProducersAndConsumersTest {

    private final MessagingProperties properties = new MessagingProperties();

    @Test
    void notificationPublisherSendsMessageWithMetadataAndSwallowsBrokerFailures() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        RabbitPaymentOutcomePublisher publisher =
                new RabbitPaymentOutcomePublisher(rabbitTemplate, properties);

        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-1", "pay-1", "PAY-1", "cust-1", "ElectroCo",
                new BigDecimal("100.00"), "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED, null,
                Instant.parse("2026-12-18T12:00:00Z"));

        publisher.publishAfterCommit(event);

        ArgumentCaptor<MessagePostProcessor> processorCaptor =
                ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate).convertAndSend(
                eq("paylink.events"),
                eq("payment.outcome"),
                eq(event),
                processorCaptor.capture());

        Message msg = processorCaptor.getValue().postProcessMessage(
                new Message(new byte[0], new MessageProperties()));
        assertEquals("evt-1", msg.getMessageProperties().getMessageId());
        assertEquals("PAY-1", msg.getMessageProperties().getCorrelationId());

        doThrow(new AmqpConnectException(new RuntimeException("RabbitMQ down")))
                .when(rabbitTemplate).convertAndSend(
                        any(String.class), any(String.class), any(Object.class), any(MessagePostProcessor.class));

        assertDoesNotThrow(() -> publisher.publishAfterCommit(event));
        assertDoesNotThrow(() -> publisher.publishAfterCommit(null));
    }

    @Test
    void notificationConsumerDelegatesOrIgnoresNull() {
        NotificationService notificationService = mock(NotificationService.class);
        RabbitPaymentOutcomeConsumer consumer =
                new RabbitPaymentOutcomeConsumer(notificationService);

        consumer.onPaymentOutcomeMessage(null);
        verifyNoInteractions(notificationService);

        PaymentOutcomeEvent event = new PaymentOutcomeEvent(
                "evt-2", "pay-2", "PAY-2", "cust-2", "AquaCo",
                new BigDecimal("200.00"), "EGP",
                NotificationOutcomeType.PAYMENT_FAILED, "Biller error",
                Instant.parse("2026-12-18T12:05:00Z"));

        consumer.onPaymentOutcomeMessage(event);
        verify(notificationService, times(1)).handlePaymentOutcome(event);
    }

    @Test
    void reconciliationPublisherWaitsForAfterCommitWhenTransactionSyncIsActive() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        RabbitReconciliationEventPublisher publisher =
                new RabbitReconciliationEventPublisher(rabbitTemplate, properties);

        assertThrows(IllegalArgumentException.class, () -> publisher.publish(null));

        ReconciliationCompleted event = new ReconciliationCompleted(
                "ELECTROCO", LocalDate.of(2026, 12, 18), 10, 0);

        TransactionSynchronizationManager.initSynchronization();
        try {
            publisher.publish(event);
            verifyNoInteractions(rabbitTemplate);
            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCommit();
            }
            verify(rabbitTemplate, times(1)).convertAndSend(
                    eq("paylink.events"),
                    eq("reconciliation.completed"),
                    eq(event),
                    any(MessagePostProcessor.class));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void reconciliationConsumerSuppressesDuplicateDeliveries() {
        ReconciliationEventLogger logger = mock(ReconciliationEventLogger.class);
        RabbitReconciliationEventConsumer consumer =
                new RabbitReconciliationEventConsumer(logger);

        consumer.onReconciliationCompletedMessage(null);
        verifyNoInteractions(logger);

        ReconciliationCompleted event = new ReconciliationCompleted(
                "AQUACO", LocalDate.of(2026, 12, 18), 5, 1);

        consumer.onReconciliationCompletedMessage(event);
        consumer.onReconciliationCompletedMessage(event);

        verify(logger, times(1)).onReconciliationCompleted(event);
    }
}
