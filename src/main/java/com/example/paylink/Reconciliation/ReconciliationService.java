package com.example.paylink.Reconciliation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ReconciliationService {

    private final Map<String, SettlementParser> parsersByBillerId;
    private final SettlementFileProvider files;
    private final InternalPaymentProvider payments;
    private final UnknownPaymentResolver resolver;
    private final ReconciliationEventPublisher publisher;
    private final ReconciliationEngine engine;

    public ReconciliationService(Map<String, SettlementParser> parsersByBillerId,
                                 SettlementFileProvider files,
                                 InternalPaymentProvider payments,
                                 UnknownPaymentResolver resolver,
                                 ReconciliationEventPublisher publisher,
                                 ReconciliationEngine engine) {
        this.parsersByBillerId = parsersByBillerId;
        this.files = files;
        this.payments = payments;
        this.resolver = resolver;
        this.publisher = publisher;
        this.engine = engine;
    }

    public ReconciliationReport reconcile(String billerId, LocalDate day) {
        if (billerId == null || day == null) {
            throw new IllegalArgumentException("billerId and day must not be null");
        }
        SettlementParser parser = parsersByBillerId.get(billerId);
        if (parser == null) {
            throw new IllegalArgumentException("no settlement parser registered for biller: " + billerId);
        }

        Optional<InputStream> file = files.findFile(billerId, day);
        if (file.isEmpty()) {
            return new ReconciliationReport(day, 0, List.of(), List.of(), BigDecimal.ZERO);
        }

        List<SettlementRecord> settlement;
        try (InputStream in = file.get()) {
            settlement = parser.parse(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        List<InternalPayment> internalPayments = payments.findByBillerAndDay(billerId, day);
        ReconciliationReport report = engine.reconcile(day, settlement, internalPayments);

        for (UnknownResolution resolution : report.resolutions()) {
            switch (resolution.outcome()) {
                case COMPLETED -> resolver.markCompleted(resolution.paymentReference());
                case FAILED -> resolver.markFailedAndRefund(resolution.paymentReference());
            }
        }

        publisher.publish(new ReconciliationCompleted(
                billerId, day, report.matchedCount(), report.discrepancies().size()));
        return report;
    }
}