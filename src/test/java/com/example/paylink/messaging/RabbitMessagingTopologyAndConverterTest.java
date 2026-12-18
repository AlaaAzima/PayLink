package com.example.paylink.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.example.paylink.Reconciliation.ReconciliationCompleted;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationOutcomeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;

class RabbitMessagingTopologyAndConverterTest {

    private final MessagingProperties properties = new MessagingProperties();
    private final RabbitMessagingConfig config = new RabbitMessagingConfig();

    @Test
    void shouldDeclareExchangesDurableQueuesDlqsAndBindings() {
        TopicExchange eventsExchange = config.paylinkEventsExchange(properties);
        DirectExchange dlx = config.paylinkDeadLetterExchange(properties);

        Queue notifQueue = config.notificationsQueue(properties);
        Queue notifDlq = config.notificationsDeadLetterQueue(properties);
        Binding notifBinding = config.notificationsBinding(notifQueue, eventsExchange, properties);
        Binding notifDlqBinding = config.notificationsDlqBinding(notifDlq, dlx, properties);

        Queue reconQueue = config.reconciliationQueue(properties);
        Queue reconDlq = config.reconciliationDeadLetterQueue(properties);
        Binding reconBinding = config.reconciliationBinding(reconQueue, eventsExchange, properties);
        Binding reconDlqBinding = config.reconciliationDlqBinding(reconDlq, dlx, properties);

        assertEquals("paylink.events", eventsExchange.getName());
        assertEquals("paylink.events.dlx", dlx.getName());
        assertEquals("paylink.events.dlx", notifQueue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("payment.outcome.dlq", notifQueue.getArguments().get("x-dead-letter-routing-key"));
        assertEquals("payment.outcome", notifBinding.getRoutingKey());
        assertEquals("payment.outcome.dlq", notifDlqBinding.getRoutingKey());

        assertEquals("paylink.events.dlx", reconQueue.getArguments().get("x-dead-letter-exchange"));
        assertEquals("reconciliation.completed.dlq", reconQueue.getArguments().get("x-dead-letter-routing-key"));
        assertEquals("reconciliation.completed", reconBinding.getRoutingKey());
        assertEquals("reconciliation.completed.dlq", reconDlqBinding.getRoutingKey());
    }

    @Test
    void shouldSerializeAndDeserializePaymentOutcomeAndReconciliationEvents() {
        JacksonJsonMessageConverter converter = RabbitMessagingConfig.createJsonMessageConverter();

        PaymentOutcomeEvent paymentEvent = new PaymentOutcomeEvent(
                "evt-100",
                "pay-100",
                "PAY-REF-100",
                "cust-100",
                "ElectroCo",
                new BigDecimal("352.50"),
                "EGP",
                NotificationOutcomeType.PAYMENT_COMPLETED,
                null,
                Instant.parse("2026-12-18T10:15:30Z"));

        Message paymentMsg = converter.toMessage(paymentEvent, new MessageProperties());
        Object decodedPayment = converter.fromMessage(paymentMsg);
        PaymentOutcomeEvent roundTripPayment =
                assertInstanceOf(PaymentOutcomeEvent.class, decodedPayment);
        assertEquals(paymentEvent, roundTripPayment);

        ReconciliationCompleted reconEvent = new ReconciliationCompleted(
                "ELECTROCO", LocalDate.of(2026, 12, 18), 12, 1);

        Message reconMsg = converter.toMessage(reconEvent, new MessageProperties());
        assertNotNull(reconMsg.getBody());
        Object decodedRecon = converter.fromMessage(reconMsg);
        ReconciliationCompleted roundTripRecon =
                assertInstanceOf(ReconciliationCompleted.class, decodedRecon);
        assertEquals(reconEvent, roundTripRecon);
    }
}
