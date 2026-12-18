package com.example.paylink.payment.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Public read contract of Payment Processing for the Reconciliation module.
 *
 * <p>Reconciliation compares biller settlement files against these snapshots. It receives no
 * Payment entity or repository and cannot change payment state through this contract: any state
 * change must go through the approved Payment workflow (biller callback / status re-query).
 */
public interface PaymentSettlementReader {

    Optional<PaymentSettlementSnapshot> findSettlementPayment(String paymentReference, String billerId);

    List<PaymentSettlementSnapshot> findPaymentsForBillerBetween(
            String billerId, LocalDateTime startInclusive, LocalDateTime endExclusive);
}
