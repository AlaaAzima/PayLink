package com.example.paylink.Reconciliation;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ReconciliationEventLogger {

    private static final System.Logger LOG = System.getLogger(ReconciliationEventLogger.class.getName());

    @EventListener(classes = ReconciliationCompleted.class)
    public void onReconciliationCompleted(ReconciliationCompleted event) {
        if (event == null) {
            throw new IllegalArgumentException("event must not be null");
        }
        LOG.log(System.Logger.Level.INFO,
                "reconciliation completed: billerId={0}, day={1}, matchedCount={2}, discrepancyCount={3}",
                event.billerId(), event.day(), event.matchedCount(), event.discrepancyCount());
    }
}