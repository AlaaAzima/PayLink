package com.example.paylink.Reconciliation;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "paylink.messaging.broker",
        name = "enabled",
        havingValue = "false")
public class SpringReconciliationEventPublisher implements ReconciliationEventPublisher {

    private final ApplicationEventPublisher springPublisher;

    public SpringReconciliationEventPublisher(ApplicationEventPublisher springPublisher) {
        this.springPublisher = springPublisher;
    }

    @Override
    public void publish(ReconciliationCompleted event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        springPublisher.publishEvent(event);
    }
}