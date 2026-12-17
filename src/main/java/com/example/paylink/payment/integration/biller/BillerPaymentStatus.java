package com.example.paylink.payment.integration.biller;

/**
 * Normalized biller outcome reported to Payment Processing by a Biller Integration adapter.
 * Adapters translate every biller-specific protocol (REST/JSON, SOAP/XML, asynchronous
 * callbacks) into one of these four values.
 */
public enum BillerPaymentStatus {
    /** The biller confirmed it received and applied the payment. */
    COMPLETED,
    /** The biller explicitly refused the payment; funds must be released. */
    FAILED,
    /** The biller accepted the request and will confirm later (asynchronous callback). */
    ACCEPTED,
    /** No answer within the biller timeout; the outcome is unknown and funds stay held. */
    TIMEOUT
}
