package com.example.paylink.payment.integration.biller;

import java.math.BigDecimal;

/**
 * Amount quoted by a biller for a bill inquiry (FR-8). {@code supported} is false when the
 * biller/service has no live inquiry (for example a prepaid top-up or a batch biller).
 */
public record BillerInquiryResult(
        BigDecimal principalAmount,
        String currency,
        String billerReference,
        String message,
        boolean supported
) {
}
