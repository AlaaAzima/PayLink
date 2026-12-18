package com.example.paylink.Reconciliation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Component
public class ReconciliationJob {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");
    private static final System.Logger LOG = System.getLogger(ReconciliationJob.class.getName());

    private final ReconciliationService service;
    private final List<String> billerIds;
    private final Clock clock;

    public ReconciliationJob(ReconciliationService service,
                             @Value("${paylink.reconciliation.biller-ids}") List<String> billerIds,
                             Clock clock) {
        this.service = service;
        this.billerIds = billerIds;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 1 * * *", zone = "Africa/Cairo")
    public void run() {
        LocalDate yesterday = LocalDate.now(clock.withZone(CAIRO)).minusDays(1);
        for (String billerId : billerIds) {
            try {
                service.reconcile(billerId, yesterday);
            } catch (RuntimeException e) {
                LOG.log(System.Logger.Level.ERROR,
                        "reconciliation failed for biller " + billerId + " on " + yesterday, e);
            }
        }
    }
}