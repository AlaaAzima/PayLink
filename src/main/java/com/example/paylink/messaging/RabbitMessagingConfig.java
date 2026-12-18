package com.example.paylink.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures RabbitMQ exchanges, durable queues, dead-letter queues, bindings, and JSON message
 * conversion for PayLink's evolved event-driven modules (Notifications and Reconciliation).
 */
@Configuration
@EnableConfigurationProperties(MessagingProperties.class)
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RabbitMessagingConfig {

    @Bean
    public TopicExchange paylinkEventsExchange(MessagingProperties properties) {
        return new TopicExchange(properties.getExchange(), true, false);
    }

    @Bean
    public DirectExchange paylinkDeadLetterExchange(MessagingProperties properties) {
        return new DirectExchange(properties.getDeadLetterExchange(), true, false);
    }

    @Bean
    public Queue notificationsQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.getNotificationsQueue())
                .withArgument("x-dead-letter-exchange", properties.getDeadLetterExchange())
                .withArgument("x-dead-letter-routing-key", properties.getNotificationsDlqRoutingKey())
                .build();
    }

    @Bean
    public Queue notificationsDeadLetterQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.getNotificationsDlq()).build();
    }

    @Bean
    public Binding notificationsBinding(
            @Qualifier("notificationsQueue") Queue notificationsQueue,
            TopicExchange paylinkEventsExchange,
            MessagingProperties properties) {
        return BindingBuilder.bind(notificationsQueue)
                .to(paylinkEventsExchange)
                .with(properties.getNotificationsRoutingKey());
    }

    @Bean
    public Binding notificationsDlqBinding(
            @Qualifier("notificationsDeadLetterQueue") Queue notificationsDeadLetterQueue,
            DirectExchange paylinkDeadLetterExchange,
            MessagingProperties properties) {
        return BindingBuilder.bind(notificationsDeadLetterQueue)
                .to(paylinkDeadLetterExchange)
                .with(properties.getNotificationsDlqRoutingKey());
    }

    @Bean
    public Queue reconciliationQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.getReconciliationQueue())
                .withArgument("x-dead-letter-exchange", properties.getDeadLetterExchange())
                .withArgument("x-dead-letter-routing-key", properties.getReconciliationDlqRoutingKey())
                .build();
    }

    @Bean
    public Queue reconciliationDeadLetterQueue(MessagingProperties properties) {
        return QueueBuilder.durable(properties.getReconciliationDlq()).build();
    }

    @Bean
    public Binding reconciliationBinding(
            @Qualifier("reconciliationQueue") Queue reconciliationQueue,
            TopicExchange paylinkEventsExchange,
            MessagingProperties properties) {
        return BindingBuilder.bind(reconciliationQueue)
                .to(paylinkEventsExchange)
                .with(properties.getReconciliationRoutingKey());
    }

    @Bean
    public Binding reconciliationDlqBinding(
            @Qualifier("reconciliationDeadLetterQueue") Queue reconciliationDeadLetterQueue,
            DirectExchange paylinkDeadLetterExchange,
            MessagingProperties properties) {
        return BindingBuilder.bind(reconciliationDeadLetterQueue)
                .to(paylinkDeadLetterExchange)
                .with(properties.getReconciliationDlqRoutingKey());
    }

    @Bean
    public MessageConverter paylinkRabbitMessageConverter() {
        return createJsonMessageConverter();
    }

    public static JacksonJsonMessageConverter createJsonMessageConverter() {
        return new JacksonJsonMessageConverter(
                "com.example.paylink.notification.event",
                "com.example.paylink.notification.model",
                "com.example.paylink.Reconciliation",
                "java.math",
                "java.time");
    }
}
