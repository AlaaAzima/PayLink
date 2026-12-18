package com.example.paylink.Reconciliation;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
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