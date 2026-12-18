package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.ReconciliationCompleted;
import com.example.paylink.Reconciliation.ReconciliationEventLogger;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ consumer receiving {@link ReconciliationCompleted} events with bounded duplicate
 * delivery suppression before delegating to {@link ReconciliationEventLogger}.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "true",
        matchIfMissing = true)
public class RabbitReconciliationEventConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(RabbitReconciliationEventConsumer.class);
    private static final int MAX_TRACKED_EVENT_KEYS = 512;

    private final ReconciliationEventLogger logger;
    private final Set<String> processedEventKeys = Collections.synchronizedSet(
            Collections.newSetFromMap(new LinkedHashMap<>(MAX_TRACKED_EVENT_KEYS, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_TRACKED_EVENT_KEYS;
                }
            }));

    public RabbitReconciliationEventConsumer(ReconciliationEventLogger logger) {
        this.logger = Objects.requireNonNull(
                logger, "ReconciliationEventLogger must not be null");
    }

    @RabbitListener(queues = "${paylink.messaging.rabbitmq.reconciliation-queue:paylink.reconciliation.completed.queue}")
    public void onReconciliationCompletedMessage(ReconciliationCompleted event) {
        if (event == null) {
            log.warn("Ignoring null ReconciliationCompleted event received from RabbitMQ");
            return;
        }
        String eventKey = event.billerId() + "|" + event.day() + "|"
                + event.matchedCount() + "|" + event.discrepancyCount();
        if (!processedEventKeys.add(eventKey)) {
            log.debug("Ignoring duplicate ReconciliationCompleted broker event {}", eventKey);
            return;
        }
        logger.onReconciliationCompleted(event);
    }
}
