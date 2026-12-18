package com.example.paylink.Reconciliation;

public interface ReconciliationEventPublisher {

    void publish(ReconciliationCompleted event);
}