package com.example.paylink.Reconciliation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReconciliationEngineTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);

    private ReconciliationEngine engine;

    @BeforeEach
    void setUp() {
        engine = new ReconciliationEngine();
    }

    // ---- helpers ----

    private static SettlementRecord record(String billerReference, String amount, SettlementStatus status) {
        return new SettlementRecord(billerReference, new BigDecimal(amount), status, DAY);
    }

    private static InternalPayment payment(String paymentReference, String billerReference,
                                           String amount, String state) {
        return new InternalPayment(paymentReference, billerReference, new BigDecimal(amount), state);
    }

    // ---- 1: everything matches ----

    @Test
    void reconcile_everythingMatches_countsMatchesAndSumsPaidAmounts() {
        List<InternalPayment> payments = List.of(
                payment("PAY-1", "B-1", "350.00", "Completed"),
                payment("PAY-2", "B-2", "100.50", "Completed"),
                payment("PAY-3", "B-3", "80.00", "Failed"));
        List<SettlementRecord> settlement = List.of(
                record("B-1", "350.00", SettlementStatus.PAID),
                record("B-2", "100.50", SettlementStatus.PAID),
                record("B-3", "80.00", SettlementStatus.FAILED));

        ReconciliationReport report = engine.reconcile(DAY, settlement, payments);

        assertThat(report.matchedCount()).isEqualTo(3);
        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.resolutions()).isEmpty();
        // only PAID lines are summed: 350.00 + 100.50, the FAILED 80.00 is not
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(new BigDecimal("450.50"));
    }

    // ---- 2: MISSING_AT_BILLER ----

    @Test
    void reconcile_completedHereAbsentAtBiller_isMissingAtBiller() {
        ReconciliationReport report = engine.reconcile(DAY, List.of(),
                List.of(payment("PAY-1", "B-1", "350.00", "Completed")));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).hasSize(1);
        Discrepancy d = report.discrepancies().get(0);
        assertThat(d.type()).isEqualTo(DiscrepancyType.MISSING_AT_BILLER);
        assertThat(d.paymentReference()).isEqualTo("PAY-1");
        assertThat(d.billerReference()).isEqualTo("B-1");
        assertThat(d.detail()).isNotBlank();
    }

    // ---- 3: EXTRA_AT_BILLER ----

    @Test
    void reconcile_paidAtBillerAbsentHere_isExtraAtBiller() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-9", "50.00", SettlementStatus.PAID)), List.of());

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).hasSize(1);
        Discrepancy d = report.discrepancies().get(0);
        assertThat(d.type()).isEqualTo(DiscrepancyType.EXTRA_AT_BILLER);
        assertThat(d.paymentReference()).isNull();
        assertThat(d.billerReference()).isEqualTo("B-9");
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(new BigDecimal("50.00"));
    }

    @Test
    void reconcile_failedAtBillerAbsentHere_isNotADiscrepancy() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-9", "50.00", SettlementStatus.FAILED)), List.of());

        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    // ---- 4: AMOUNT_MISMATCH ----

    @Test
    void reconcile_sameReferenceDifferentAmount_isAmountMismatch() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.01", SettlementStatus.PAID)),
                List.of(payment("PAY-1", "B-1", "350.00", "Completed")));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).hasSize(1);
        Discrepancy d = report.discrepancies().get(0);
        assertThat(d.type()).isEqualTo(DiscrepancyType.AMOUNT_MISMATCH);
        assertThat(d.paymentReference()).isEqualTo("PAY-1");
        assertThat(d.billerReference()).isEqualTo("B-1");
        assertThat(d.detail()).contains("350.00").contains("350.01");
    }

    @Test
    void reconcile_failedAndFailedAtBillerWithDifferentAmount_isAmountMismatch() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "80.01", SettlementStatus.FAILED)),
                List.of(payment("PAY-1", "B-1", "80.00", "Failed")));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).hasSize(1);
        assertThat(report.discrepancies().get(0).type()).isEqualTo(DiscrepancyType.AMOUNT_MISMATCH);
    }

    // ---- 5: HARD CASE #7 ----

    @ParameterizedTest(name = "we have {0}, the file says PAID -> STATUS_MISMATCH")
    @ValueSource(strings = {"Failed", "Refunded"})
    void reconcile_failedOrRefundedHereButPaidAtBiller_isFlaggedAsStatusMismatch(String state) {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", SettlementStatus.PAID)),
                List.of(payment("PAY-1", "B-1", "350.00", state)));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).hasSize(1);
        Discrepancy d = report.discrepancies().get(0);
        assertThat(d.type()).isEqualTo(DiscrepancyType.STATUS_MISMATCH);
        assertThat(d.paymentReference()).isEqualTo("PAY-1");
        assertThat(d.billerReference()).isEqualTo("B-1");
        assertThat(d.detail()).isNotBlank();
        // the engine only reports: it proposes no resolution for a Failed or Refunded payment
        assertThat(report.resolutions()).isEmpty();
    }

    // ---- 6: Completed here, FAILED at the biller ----

    @Test
    void reconcile_completedHereButFailedAtBiller_isStatusMismatch() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", SettlementStatus.FAILED)),
                List.of(payment("PAY-1", "B-1", "350.00", "Completed")));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).hasSize(1);
        assertThat(report.discrepancies().get(0).type()).isEqualTo(DiscrepancyType.STATUS_MISMATCH);
    }

    // ---- 7: Failed / Refunded here and consistent at the biller ----

    @ParameterizedTest(name = "{0} here, absent at the biller -> matched")
    @ValueSource(strings = {"Failed", "Refunded"})
    void reconcile_failedOrRefundedHereAbsentAtBiller_isMatched(String state) {
        ReconciliationReport report = engine.reconcile(DAY, List.of(),
                List.of(payment("PAY-1", "B-1", "350.00", state)));

        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(report.discrepancies()).isEmpty();
    }

    @ParameterizedTest(name = "{0} here, FAILED at the biller -> matched")
    @ValueSource(strings = {"Failed", "Refunded"})
    void reconcile_failedOrRefundedHereAndFailedAtBiller_isMatched(String state) {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", SettlementStatus.FAILED)),
                List.of(payment("PAY-1", "B-1", "350.00", state)));

        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(report.discrepancies()).isEmpty();
    }

    // ---- 8: Unknown payments (decision Q2) ----

    @ParameterizedTest(name = "Unknown here, {0} in the file -> {1}")
    @CsvSource({
            "PAID,   COMPLETED",
            "FAILED, FAILED"
    })
    void reconcile_unknownPaymentPresentInFile_resolvesFromTheFileStatus(
            SettlementStatus fileStatus, UnknownOutcome expected) {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", fileStatus)),
                List.of(payment("PAY-1", "B-1", "350.00", "Unknown")));

        assertThat(report.resolutions()).containsExactly(new UnknownResolution("PAY-1", expected));
    }

    @Test
    void reconcile_unknownPaymentAbsentFromFile_resolvesToFailed() {
        ReconciliationReport report = engine.reconcile(DAY, List.of(),
                List.of(payment("PAY-1", "B-1", "350.00", "Unknown")));

        assertThat(report.resolutions())
                .containsExactly(new UnknownResolution("PAY-1", UnknownOutcome.FAILED));
    }

    @Test
    void reconcile_unknownPayment_isNeitherMatchedNorADiscrepancy() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", SettlementStatus.PAID)),
                List.of(payment("PAY-1", "B-1", "350.00", "Unknown")));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).isEmpty();
        // a PAID line of an Unknown payment is a known reference, so it is not EXTRA_AT_BILLER
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(new BigDecimal("350.00"));
    }

    // ---- 9: ignored states ----

    @ParameterizedTest(name = "{0} payment without a settlement line is ignored")
    @ValueSource(strings = {"Rejected", "Initiated", "FundsHeld", "SentToBiller"})
    void reconcile_ignoredStates_produceNothing(String state) {
        ReconciliationReport report = engine.reconcile(DAY, List.of(),
                List.of(payment("PAY-1", "B-1", "350.00", state)));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.resolutions()).isEmpty();
    }

    // Pins assumption 6: the payment is "ours", so a PAID line for it is not EXTRA_AT_BILLER.
    @ParameterizedTest(name = "{0} payment with a PAID line is still ignored")
    @ValueSource(strings = {"Rejected", "Initiated", "FundsHeld", "SentToBiller"})
    void reconcile_ignoredStateWithPaidLine_isNotReportedAsExtra(String state) {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", SettlementStatus.PAID)),
                List.of(payment("PAY-1", "B-1", "350.00", state)));

        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.resolutions()).isEmpty();
    }

    // ---- 10: empty and null input ----

    @Test
    void reconcile_emptyInputs_returnsEmptyReport() {
        ReconciliationReport report = engine.reconcile(DAY, List.of(), List.of());

        assertThat(report.day()).isEqualTo(DAY);
        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.resolutions()).isEmpty();
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void reconcile_nullDay_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> engine.reconcile(null, List.of(), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconcile_nullSettlement_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> engine.reconcile(DAY, null, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconcile_nullPayments_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> engine.reconcile(DAY, List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- 11: amounts compared with compareTo ----

    @Test
    void reconcile_amountsWithDifferentScale_areEqual() {
        ReconciliationReport report = engine.reconcile(DAY,
                List.of(record("B-1", "350.00", SettlementStatus.PAID)),
                List.of(payment("PAY-1", "B-1", "350.0", "Completed")));

        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(report.discrepancies()).isEmpty();
    }

    // ---- a mixed day ----

    @Test
    void reconcile_mixedDay_reportsEveryBucketOnce() {
        List<InternalPayment> payments = List.of(
                payment("PAY-1", "B-1", "100.00", "Completed"),   // matched
                payment("PAY-2", "B-2", "200.00", "Completed"),   // missing at biller
                payment("PAY-3", "B-3", "300.00", "Failed"),      // PAID in the file
                payment("PAY-4", "B-4", "400.00", "Unknown"));    // PAID in the file
        List<SettlementRecord> settlement = List.of(
                record("B-1", "100.00", SettlementStatus.PAID),
                record("B-3", "300.00", SettlementStatus.PAID),
                record("B-4", "400.00", SettlementStatus.PAID),
                record("B-9", "50.00", SettlementStatus.PAID));   // extra at biller

        ReconciliationReport report = engine.reconcile(DAY, settlement, payments);

        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(report.discrepancies()).extracting(Discrepancy::type)
                .containsExactlyInAnyOrder(DiscrepancyType.MISSING_AT_BILLER,
                        DiscrepancyType.STATUS_MISMATCH, DiscrepancyType.EXTRA_AT_BILLER);
        assertThat(report.resolutions())
                .containsExactly(new UnknownResolution("PAY-4", UnknownOutcome.COMPLETED));
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(new BigDecimal("850.00"));
    }
}