package com.example.paylink.payment.exception;

/**
 * Raised when an idempotency key is reused with different payment data. Reusing the key with the
 * same data replays the original payment instead (FR-10).
 */
public class DuplicatePaymentRequestException extends RuntimeException {
    public DuplicatePaymentRequestException(String message) {
        super(message);
    }
}
