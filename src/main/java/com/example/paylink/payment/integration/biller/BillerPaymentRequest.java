package com.example.paylink.payment.integration.biller;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Stable, protocol-agnostic payment request handed to Biller Integration. Payment Processing
 * never sees REST paths, SOAP envelopes, JSON/XML field names or signatures: the adapter for the
 * target biller translates this contract.
 *
 * @param paymentReference unique PayLink reference of the payment (sent to the biller)
 * @param customerInputs the validated customer inputs for the service (meter number, phone, ...)
 */
public record BillerPaymentRequest(
        String paymentReference,
        String billerId,
        String billerServiceId,
        BigDecimal principalAmount,
        String currency,
        Map<String, String> customerInputs
) {
    public BillerPaymentRequest {
        if (paymentReference == null || paymentReference.isBlank()) {
            throw new IllegalArgumentException("paymentReference is required");
        }
        if (principalAmount == null) {
            throw new IllegalArgumentException("principalAmount is required");
        }
        customerInputs = customerInputs == null ? Map.of() : Map.copyOf(customerInputs);
    }
}
