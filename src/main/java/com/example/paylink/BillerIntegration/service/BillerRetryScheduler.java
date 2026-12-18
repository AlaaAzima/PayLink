package com.example.paylink.BillerIntegration.service;

import com.example.paylink.BillerIntegration.adapter.BillerAdapter;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.AdapterPaymentResult;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.model.PendingBillerRetry;
import com.example.paylink.BillerIntegration.port.PaymentResultPort;
import com.example.paylink.BillerIntegration.repository.PendingBillerRetryRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BillerRetryScheduler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BillerRetryScheduler.class);
    private final PendingBillerRetryRepository repository;
    private final BillerIntegrationService integrationService;
    private final BillerIntegrationProperties properties;
    private final PaymentResultPort paymentResultPort;

    public BillerRetryScheduler(PendingBillerRetryRepository repository, BillerIntegrationService integrationService,
            BillerIntegrationProperties properties, PaymentResultPort paymentResultPort) {
        this.repository = repository; this.integrationService = integrationService; this.properties = properties;
        this.paymentResultPort = paymentResultPort;
    }

    @Scheduled(fixedDelayString = "${paylink.biller-integration.retry-poll-delay:PT10S}")
    @Transactional
    public void retryDuePayments() {
        for (PendingBillerRetry retry : repository.findByActiveTrueAndNextRetryAtLessThanEqual(Instant.now())) {
            AdapterPaymentResult result;
            try {
                BillerAdapter adapter = integrationService.adapterFor(retry.getBillerName());
                result = adapter.queryPayment(retry.getPaymentReference());
            } catch (Exception ex) {
                LOGGER.warn("Biller status re-query failed for payment {}: {}", retry.getPaymentReference(), ex.getMessage());
                scheduleNextOrStop(retry);
                repository.save(retry);
                continue;
            }
            if (result.outcome() == BillerOutcome.SUCCESS || result.outcome() == BillerOutcome.FAILED) {
                try {
                    paymentResultPort.onBillerResult(retry.getPaymentReference(), result.outcome(), result.message());
                    retry.deactivate();
                } catch (Exception ex) {
                    // Do not consume a biller retry when the downstream Payment Processing module is unavailable.
                    LOGGER.error("Could not forward definitive biller result for {}: {}", retry.getPaymentReference(), ex.getMessage());
                    retry.defer(Instant.now().plusSeconds(30));
                }
            } else {
                scheduleNextOrStop(retry);
            }
            repository.save(retry);
        }
    }

    private void scheduleNextOrStop(PendingBillerRetry retry) {
        int nextIndex = retry.getAttemptsMade() + 1;
        if (nextIndex >= properties.getRetryDelays().size()) {
            retry.markAwaitingReconciliation(); // No automatic refund: the payment waits for reconciliation.
            return;
        }
        retry.scheduleNext(Instant.now().plus(properties.getRetryDelays().get(nextIndex)));
    }
}
