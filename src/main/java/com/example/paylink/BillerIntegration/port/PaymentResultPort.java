package com.example.paylink.BillerIntegration.port;

import com.example.paylink.BillerIntegration.dto.BillerOutcome;

/** Implemented by Payment Processing to receive definitive external biller outcomes. */
public interface PaymentResultPort {
    void onBillerResult(String paymentReference, BillerOutcome outcome, String reason);
}
