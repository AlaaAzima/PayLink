package com.example.paylink.Reconciliation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReconciliationEngine {

    public ReconciliationReport reconcile(LocalDate day, List<SettlementRecord> settlement,
                                          List<InternalPayment> payments) {
        if (day == null || settlement == null || payments == null) {
            throw new IllegalArgumentException("day, settlement and payments must not be null");
        }

        Map<String, SettlementRecord> byReference = new HashMap<>();
        BigDecimal totalSettled = BigDecimal.ZERO;
        for (SettlementRecord record : settlement) {
            byReference.put(record.billerReference(), record);
            if (record.status() == SettlementStatus.PAID) {
                totalSettled = totalSettled.add(record.amount());
            }
        }

        Set<String> knownReferences = new HashSet<>();
        List<Discrepancy> discrepancies = new ArrayList<>();
        List<UnknownResolution> resolutions = new ArrayList<>();
        int matchedCount = 0;

        for (InternalPayment payment : payments) {
            knownReferences.add(payment.billerReference());
            SettlementRecord record = byReference.get(payment.billerReference());

            switch (payment.state()) {
                case "Completed" -> {
                    if (record == null) {
                        discrepancies.add(discrepancy(DiscrepancyType.MISSING_AT_BILLER, payment,
                                "Completed here but no record at the biller"));
                    } else if (record.status() != SettlementStatus.PAID) {
                        discrepancies.add(discrepancy(DiscrepancyType.STATUS_MISMATCH, payment,
                                "Completed here but FAILED at the biller"));
                    } else if (!sameAmount(payment, record)) {
                        discrepancies.add(amountMismatch(payment, record));
                    } else {
                        matchedCount++;
                    }
                }
                case "Failed", "Refunded" -> {
                    if (record == null) {
                        matchedCount++;
                    } else if (record.status() == SettlementStatus.PAID) {
                        discrepancies.add(discrepancy(DiscrepancyType.STATUS_MISMATCH, payment,
                                payment.state() + " here but PAID at the biller"));
                    } else if (!sameAmount(payment, record)) {
                        discrepancies.add(amountMismatch(payment, record));
                    } else {
                        matchedCount++;
                    }
                }
                case "Unknown" -> {
                    boolean paid = record != null && record.status() == SettlementStatus.PAID;
                    resolutions.add(new UnknownResolution(payment.paymentReference(),
                            paid ? UnknownOutcome.COMPLETED : UnknownOutcome.FAILED));
                }
                default -> {
                    // Rejected, Initiated, FundsHeld, SentToBiller: ignored by the reconciliation
                }
            }
        }

        for (SettlementRecord record : settlement) {
            if (record.status() == SettlementStatus.PAID
                    && !knownReferences.contains(record.billerReference())) {
                discrepancies.add(new Discrepancy(DiscrepancyType.EXTRA_AT_BILLER, null,
                        record.billerReference(),
                        "PAID at the biller (" + record.amount().toPlainString() + ") but no payment here"));
            }
        }

        return new ReconciliationReport(day, matchedCount, discrepancies, resolutions, totalSettled);
    }

    private static boolean sameAmount(InternalPayment payment, SettlementRecord record) {
        return payment.amount().compareTo(record.amount()) == 0;
    }

    private static Discrepancy amountMismatch(InternalPayment payment, SettlementRecord record) {
        return discrepancy(DiscrepancyType.AMOUNT_MISMATCH, payment,
                "amount here " + payment.amount().toPlainString()
                        + ", amount at the biller " + record.amount().toPlainString());
    }

    private static Discrepancy discrepancy(DiscrepancyType type, InternalPayment payment, String detail) {
        return new Discrepancy(type, payment.paymentReference(), payment.billerReference(), detail);
    }
}