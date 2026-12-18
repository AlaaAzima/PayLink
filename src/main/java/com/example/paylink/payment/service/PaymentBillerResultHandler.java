package com.example.paylink.payment.service;

import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.port.PaymentResultPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Payment Processing implementation of Biller Integration's {@link PaymentResultPort} callback
 * boundary, routing asynchronous callbacks and biller status query outcomes into the payment
 * state machine.
 */
@Component
public class PaymentBillerResultHandler implements PaymentResultPort {

    private static final Logger log = LoggerFactory.getLogger(PaymentBillerResultHandler.class);

    private final PaymentService paymentService;

    public PaymentBillerResultHandler(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Override
    public void onBillerResult(String paymentReference, BillerOutcome outcome, String reason) {
        if (outcome == null || outcome == BillerOutcome.ACCEPTED || outcome == BillerOutcome.UNKNOWN) {
            log.debug("Ignoring non-definitive biller outcome {} for payment {}",
                    outcome, paymentReference);
            return;
        }
        boolean success = outcome == BillerOutcome.SUCCESS;
        paymentService.handleBillerCallback(
                paymentReference,
                success,
                null,
                outcome.name(),
                reason);
    }
}
