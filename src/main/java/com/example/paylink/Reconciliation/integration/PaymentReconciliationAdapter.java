package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.InternalPayment;
import com.example.paylink.Reconciliation.InternalPaymentProvider;
import com.example.paylink.Reconciliation.UnknownPaymentResolver;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.service.PaymentService;
import com.example.paylink.payment.service.PaymentSettlementReader;
import com.example.paylink.payment.service.PaymentSettlementSnapshot;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Bridges Reconciliation's ports ({@link InternalPaymentProvider} and
 * {@link UnknownPaymentResolver}) to Payment Processing's public contracts
 * ({@link PaymentSettlementReader} and {@link PaymentService}).
 */
@Component
public class PaymentReconciliationAdapter implements InternalPaymentProvider, UnknownPaymentResolver {

    private final PaymentSettlementReader settlementReader;
    private final PaymentService paymentService;

    public PaymentReconciliationAdapter(
            PaymentSettlementReader settlementReader,
            PaymentService paymentService) {
        this.settlementReader = settlementReader;
        this.paymentService = paymentService;
    }

    @Override
    public List<InternalPayment> findByBillerAndDay(String billerId, LocalDate day) {
        String resolvedBillerId = normalizeBillerId(billerId);
        LocalDateTime start = day.atStartOfDay();
        LocalDateTime end = day.plusDays(1).atStartOfDay();
        return settlementReader.findPaymentsForBillerBetween(resolvedBillerId, start, end)
                .stream()
                .map(this::toInternalPayment)
                .toList();
    }

    @Override
    public void markCompleted(String paymentReference) {
        paymentService.handleBillerCallback(
                paymentReference,
                true,
                null,
                "RECON_COMPLETED",
                "Confirmed by nightly reconciliation settlement file");
    }

    @Override
    public void markFailedAndRefund(String paymentReference) {
        paymentService.handleBillerCallback(
                paymentReference,
                false,
                null,
                "RECON_FAILED",
                "Reconciliation found no confirmed payment at biller");
    }

    private InternalPayment toInternalPayment(PaymentSettlementSnapshot snapshot) {
        String billerRef = (snapshot.billerReference() != null && !snapshot.billerReference().isBlank())
                ? snapshot.billerReference()
                : snapshot.reference();
        return new InternalPayment(
                snapshot.reference(),
                billerRef,
                snapshot.principalAmount(),
                mapState(snapshot.status()));
    }

    public static String normalizeBillerId(String billerId) {
        if (billerId == null) {
            return null;
        }
        String upper = billerId.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "ELECTRO" -> "ELECTROCO";
            case "AQUA" -> "AQUACO";
            default -> upper;
        };
    }

    private static String mapState(PaymentStatus status) {
        return switch (status) {
            case INITIATED -> "Initiated";
            case FUNDS_HELD -> "FundsHeld";
            case SENT_TO_BILLER -> "SentToBiller";
            case COMPLETED -> "Completed";
            case FAILED -> "Failed";
            case UNKNOWN -> "Unknown";
            case REJECTED -> "Rejected";
            case REFUNDED -> "Refunded";
        };
    }
}
