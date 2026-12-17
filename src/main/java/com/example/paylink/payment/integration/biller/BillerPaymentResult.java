package com.example.paylink.payment.integration.biller;

import java.util.Objects;

/**
 * Normalized result of a biller payment call, status inquiry or asynchronous callback.
 *
 * <p>An adapter must return {@link BillerPaymentStatus#TIMEOUT} whenever the biller does not
 * answer within the configured timeout: Payment Processing then moves the payment to UNKNOWN
 * and keeps funds held. A timeout must never be reported as FAILED.
 */
public record BillerPaymentResult(
        BillerPaymentStatus status,
        String billerReference,
        String responseCode,
        String message
) {
    public BillerPaymentResult {
        Objects.requireNonNull(status, "status is required");
    }

    public static BillerPaymentResult completed(String billerReference, String code, String message) {
        return new BillerPaymentResult(BillerPaymentStatus.COMPLETED, billerReference, code, message);
    }

    public static BillerPaymentResult failed(String billerReference, String code, String message) {
        return new BillerPaymentResult(BillerPaymentStatus.FAILED, billerReference, code, message);
    }

    public static BillerPaymentResult accepted(String billerReference, String code, String message) {
        return new BillerPaymentResult(BillerPaymentStatus.ACCEPTED, billerReference, code, message);
    }

    public static BillerPaymentResult timeout(String billerReference, String code, String message) {
        return new BillerPaymentResult(BillerPaymentStatus.TIMEOUT, billerReference, code, message);
    }
}
