package com.example.paylink.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized RabbitMQ exchange, queue, routing key, and dead-letter queue configuration for
 * PayLink's asynchronous domain event flows.
 */
@ConfigurationProperties(prefix = "paylink.messaging.rabbitmq")
public class MessagingProperties {

    private String exchange = "paylink.events";
    private String deadLetterExchange = "paylink.events.dlx";
    private String notificationsQueue = "paylink.notifications.payment-outcome.queue";
    private String notificationsRoutingKey = "payment.outcome";
    private String notificationsDlq = "paylink.notifications.payment-outcome.dlq";
    private String notificationsDlqRoutingKey = "payment.outcome.dlq";
    private String reconciliationQueue = "paylink.reconciliation.completed.queue";
    private String reconciliationRoutingKey = "reconciliation.completed";
    private String reconciliationDlq = "paylink.reconciliation.completed.dlq";
    private String reconciliationDlqRoutingKey = "reconciliation.completed.dlq";

    public String getExchange() {
        return exchange;
    }

    public void setExchange(String exchange) {
        this.exchange = exchange;
    }

    public String getDeadLetterExchange() {
        return deadLetterExchange;
    }

    public void setDeadLetterExchange(String deadLetterExchange) {
        this.deadLetterExchange = deadLetterExchange;
    }

    public String getNotificationsQueue() {
        return notificationsQueue;
    }

    public void setNotificationsQueue(String notificationsQueue) {
        this.notificationsQueue = notificationsQueue;
    }

    public String getNotificationsRoutingKey() {
        return notificationsRoutingKey;
    }

    public void setNotificationsRoutingKey(String notificationsRoutingKey) {
        this.notificationsRoutingKey = notificationsRoutingKey;
    }

    public String getNotificationsDlq() {
        return notificationsDlq;
    }

    public void setNotificationsDlq(String notificationsDlq) {
        this.notificationsDlq = notificationsDlq;
    }

    public String getNotificationsDlqRoutingKey() {
        return notificationsDlqRoutingKey;
    }

    public void setNotificationsDlqRoutingKey(String notificationsDlqRoutingKey) {
        this.notificationsDlqRoutingKey = notificationsDlqRoutingKey;
    }

    public String getReconciliationQueue() {
        return reconciliationQueue;
    }

    public void setReconciliationQueue(String reconciliationQueue) {
        this.reconciliationQueue = reconciliationQueue;
    }

    public String getReconciliationRoutingKey() {
        return reconciliationRoutingKey;
    }

    public void setReconciliationRoutingKey(String reconciliationRoutingKey) {
        this.reconciliationRoutingKey = reconciliationRoutingKey;
    }

    public String getReconciliationDlq() {
        return reconciliationDlq;
    }

    public void setReconciliationDlq(String reconciliationDlq) {
        this.reconciliationDlq = reconciliationDlq;
    }

    public String getReconciliationDlqRoutingKey() {
        return reconciliationDlqRoutingKey;
    }

    public void setReconciliationDlqRoutingKey(String reconciliationDlqRoutingKey) {
        this.reconciliationDlqRoutingKey = reconciliationDlqRoutingKey;
    }
}
