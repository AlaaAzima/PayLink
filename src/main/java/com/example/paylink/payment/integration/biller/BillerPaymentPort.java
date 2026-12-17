package com.example.paylink.payment.integration.biller;

import java.util.Map;

/**
 * Public port from Payment Processing to Biller Integration.
 *
 * <p>The Biller Integration module implements this contract with one adapter per biller
 * (ElectroCo REST/JSON, AquaCo SOAP/XML, TopUpNet asynchronous, ...). Adding a new biller only
 * adds an adapter behind this port; Payment business logic never changes. Until that module
 * lands, {@link MockBillerPaymentAdapter} provides the deterministic mock behaviour required by
 * the Student Brief ("a small program that follows the contract and can be told to fail on
 * purpose") so Payment Processing is complete and testable on its own.
 */
public interface BillerPaymentPort {

    /**
     * Sends a held payment to the biller. Adapters must enforce the configured biller timeout
     * (10 seconds for live billers) and report {@code TIMEOUT} instead of hanging or guessing.
     */
    BillerPaymentResult pay(BillerPaymentRequest request);

    /**
     * Re-queries the status of an already-sent payment (used for UNKNOWN payments). This is a
     * status inquiry only: it must never create a second charge at the biller.
     */
    BillerPaymentResult queryStatus(BillerPaymentRequest request);

    /** Asks the biller what a customer owes before paying (FR-8). */
    BillerInquiryResult inquire(String billerId, String billerServiceId,
                                  Map<String, String> customerInputs);
}
