package com.example.paylink.payment.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled driver for the UNKNOWN payment re-query schedule (1, 5 and 15 minutes after the
 * biller timeout, Brief 2.6). Scheduling itself is enabled by the application-wide
 * {@code @EnableScheduling} of the Notifications module configuration.
 */
@Component
@ConditionalOnProperty(
        prefix = "paylink.payment",
        name = "retry-scheduler-enabled",
        havingValue = "true",
        matchIfMissing = true)
public class PaymentRetryScheduler {

    private final PaymentService paymentService;

    public PaymentRetryScheduler(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Scheduled(fixedDelayString = "${paylink.payment.retry-poll-delay:30s}")
    public void pollAndRetryUnknownPayments() {
        paymentService.retryDueUnknownPayments();
    }
}
