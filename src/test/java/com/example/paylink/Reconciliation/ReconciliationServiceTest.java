package com.example.paylink.Reconciliation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReconciliationServiceTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 15);
    private static final String BILLER = "ELECTRO";
    private static final String HEADER = "billerReference,amount,status,date";

    // ---- hand-written fakes and recorders ----

    private static class RecordingResolver implements UnknownPaymentResolver {
        final List<String> completed = new ArrayList<>();
        final List<String> failedAndRefunded = new ArrayList<>();

        @Override
        public void markCompleted(String paymentReference) {
            completed.add(paymentReference);
        }

        @Override
        public void markFailedAndRefund(String paymentReference) {
            failedAndRefunded.add(paymentReference);
        }
    }

    private final RecordingResolver resolver = new RecordingResolver();
    private final List<ReconciliationCompleted> events = new ArrayList<>();
    private final List<String> fileRequests = new ArrayList<>();
    private final List<String> paymentRequests = new ArrayList<>();

    private String fileContent;                       // null = the biller has no file for that day
    private List<InternalPayment> payments = List.of();
    private ReconciliationService service;

    @BeforeEach
    void setUp() {
        SettlementParser stubParser = file -> List.of(
                new SettlementRecord("A-1", new BigDecimal("10.00"), SettlementStatus.PAID, DAY));
        Map<String, SettlementParser> parsers = Map.of(
                "ELECTRO", new CsvSettlementParser(),
                "AQUA", stubParser);

        SettlementFileProvider files = (billerId, day) -> {
            fileRequests.add(billerId + "@" + day);
            return Optional.ofNullable(fileContent)
                    .map(c -> (InputStream) new ByteArrayInputStream(c.getBytes(StandardCharsets.UTF_8)));
        };
        InternalPaymentProvider paymentProvider = (billerId, day) -> {
            paymentRequests.add(billerId + "@" + day);
            return payments;
        };
        ReconciliationEventPublisher publisher = events::add;

        service = new ReconciliationService(parsers, files, paymentProvider, resolver,
                publisher, new ReconciliationEngine());
    }

    // ---- helpers ----

    private static String csv(String... lines) {
        return HEADER + "\n" + String.join("\n", lines);
    }

    private static InternalPayment payment(String paymentReference, String billerReference,
                                           String amount, String state) {
        return new InternalPayment(paymentReference, billerReference, new BigDecimal(amount), state);
    }

    // ---- 1: happy path ----

    @Test
    void reconcile_happyPath_returnsReportAndPublishesOneEvent() {
        fileContent = csv(
                "B-1,350.00,PAID,2026-12-15",
                "B-2,100.00,PAID,2026-12-15",
                "B-9,50.00,PAID,2026-12-15");                       // extra at biller
        payments = List.of(
                payment("PAY-1", "B-1", "350.00", "Completed"),
                payment("PAY-2", "B-2", "100.00", "Completed"),
                payment("PAY-3", "B-3", "80.00", "Failed"));        // absent at biller: matched

        ReconciliationReport report = service.reconcile(BILLER, DAY);

        assertThat(report.day()).isEqualTo(DAY);
        assertThat(report.matchedCount()).isEqualTo(3);
        assertThat(report.discrepancies()).hasSize(1);
        assertThat(report.discrepancies().get(0).type()).isEqualTo(DiscrepancyType.EXTRA_AT_BILLER);
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(new BigDecimal("500.00"));

        assertThat(events).containsExactly(new ReconciliationCompleted(BILLER, DAY, 3, 1));
        assertThat(resolver.completed).isEmpty();
        assertThat(resolver.failedAndRefunded).isEmpty();
    }

    @Test
    void reconcile_asksThePortsForTheRightBillerAndDay() {
        fileContent = csv("B-1,350.00,PAID,2026-12-15");
        payments = List.of(payment("PAY-1", "B-1", "350.00", "Completed"));

        service.reconcile(BILLER, DAY);

        assertThat(fileRequests).containsExactly("ELECTRO@2026-12-15");
        assertThat(paymentRequests).containsExactly("ELECTRO@2026-12-15");
    }

    @Test
    void reconcile_usesTheParserOfTheBiller() {
        fileContent = "content is ignored by the stub parser of AQUA";
        payments = List.of(payment("PAY-A", "A-1", "10.00", "Completed"));

        ReconciliationReport report = service.reconcile("AQUA", DAY);

        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(events).containsExactly(new ReconciliationCompleted("AQUA", DAY, 1, 0));
    }

    // ---- 2: Unknown payments (decision Q2) ----

    @Test
    void reconcile_unknownPayments_areResolvedThroughTheResolver() {
        fileContent = csv(
                "B-1,350.00,PAID,2026-12-15",       // Unknown + PAID   -> completed
                "B-3,80.00,FAILED,2026-12-15");     // Unknown + FAILED -> failed and refunded
        payments = List.of(
                payment("PAY-1", "B-1", "350.00", "Unknown"),
                payment("PAY-2", "B-2", "100.00", "Unknown"),       // absent -> failed and refunded
                payment("PAY-3", "B-3", "80.00", "Unknown"));

        ReconciliationReport report = service.reconcile(BILLER, DAY);

        assertThat(resolver.completed).containsExactly("PAY-1");
        assertThat(resolver.failedAndRefunded).containsExactly("PAY-2", "PAY-3");
        assertThat(report.resolutions()).hasSize(3);
        assertThat(report.discrepancies()).isEmpty();
        assertThat(events).containsExactly(new ReconciliationCompleted(BILLER, DAY, 0, 0));
    }

    // ---- 3: HARD CASE #7 ----

    @ParameterizedTest(name = "we have {0}, the file says PAID -> flagged, nothing changed")
    @ValueSource(strings = {"Failed", "Refunded"})
    void reconcile_failedHereButPaidInFile_isFlaggedAndNoResolverMethodIsCalled(String state) {
        fileContent = csv("B-1,350.00,PAID,2026-12-15");
        payments = List.of(payment("PAY-1", "B-1", "350.00", state));

        ReconciliationReport report = service.reconcile(BILLER, DAY);

        assertThat(report.discrepancies()).hasSize(1);
        assertThat(report.discrepancies().get(0).type()).isEqualTo(DiscrepancyType.STATUS_MISMATCH);
        assertThat(report.discrepancies().get(0).paymentReference()).isEqualTo("PAY-1");
        assertThat(report.resolutions()).isEmpty();

        assertThat(resolver.completed).isEmpty();
        assertThat(resolver.failedAndRefunded).isEmpty();
        // the discrepancy is reported to the rest of the system through the event
        assertThat(events).containsExactly(new ReconciliationCompleted(BILLER, DAY, 0, 1));
    }

    // ---- 4: no file for that day ----

    @Test
    void reconcile_noFileForThatDay_returnsEmptyReportAndTouchesNothing() {
        fileContent = null;
        payments = List.of(payment("PAY-1", "B-1", "350.00", "Unknown"));

        ReconciliationReport report = service.reconcile(BILLER, DAY);

        assertThat(report.day()).isEqualTo(DAY);
        assertThat(report.matchedCount()).isZero();
        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.resolutions()).isEmpty();
        assertThat(report.totalSettledAmount()).isEqualByComparingTo(BigDecimal.ZERO);

        assertThat(resolver.completed).isEmpty();
        assertThat(resolver.failedAndRefunded).isEmpty();
        assertThat(events).isEmpty();
    }

    // ---- 5: invalid file ----

    @Test
    void reconcile_invalidFile_propagatesAndChangesNothing() {
        fileContent = "wrong,header\nB-1,350.00,PAID,2026-12-15";
        payments = List.of(payment("PAY-1", "B-1", "350.00", "Unknown"));

        assertThatThrownBy(() -> service.reconcile(BILLER, DAY))
                .isInstanceOf(InvalidSettlementFileException.class);

        assertThat(resolver.completed).isEmpty();
        assertThat(resolver.failedAndRefunded).isEmpty();
        assertThat(events).isEmpty();
    }

    @Test
    void reconcile_invalidLineInTheMiddleOfTheFile_changesNothing() {
        fileContent = csv(
                "B-1,350.00,PAID,2026-12-15",
                "B-2,abc,PAID,2026-12-15");
        payments = List.of(payment("PAY-1", "B-1", "350.00", "Unknown"));

        assertThatThrownBy(() -> service.reconcile(BILLER, DAY))
                .isInstanceOf(InvalidSettlementFileException.class);

        assertThat(resolver.completed).isEmpty();
        assertThat(resolver.failedAndRefunded).isEmpty();
        assertThat(events).isEmpty();
    }

    // ---- 6: biller without a parser ----

    @Test
    void reconcile_billerWithoutParser_throwsIllegalArgumentException() {
        fileContent = csv("B-1,350.00,PAID,2026-12-15");

        assertThatThrownBy(() -> service.reconcile("GAS", DAY))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("GAS");

        assertThat(fileRequests).isEmpty();
        assertThat(resolver.completed).isEmpty();
        assertThat(resolver.failedAndRefunded).isEmpty();
        assertThat(events).isEmpty();
    }

    // ---- null arguments ----

    @Test
    void reconcile_nullBillerId_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> service.reconcile(null, DAY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconcile_nullDay_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> service.reconcile(BILLER, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}