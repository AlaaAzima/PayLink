package com.example.paylink.Reconciliation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class ReconciliationJobTest {

    private final List<String> fileRequests = new ArrayList<>();

    // ---- helper: a real service with fake ports; the file provider records what the job asks for ----

    private ReconciliationService serviceWith(SettlementFileProvider files) {
        Map<String, SettlementParser> parsers = Map.of(
                "ELECTRO", new CsvSettlementParser(),
                "AQUA", new CsvSettlementParser());
        UnknownPaymentResolver resolver = new UnknownPaymentResolver() {
            @Override public void markCompleted(String paymentReference) { }
            @Override public void markFailedAndRefund(String paymentReference) { }
        };
        return new ReconciliationService(parsers, files, (billerId, day) -> List.of(),
                resolver, event -> { }, new ReconciliationEngine());
    }

    private SettlementFileProvider recordingFiles() {
        return (billerId, day) -> {
            fileRequests.add(billerId + "@" + day);
            return Optional.empty();
        };
    }

    private static Clock clockAt(String instant) {
        // The clock zone is UTC on purpose: the job itself must switch to Africa/Cairo.
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    // ---- 7: yesterday in Cairo time ----

    @ParameterizedTest(name = "now {0} -> reconciles {1}")
    @CsvSource({
            "2026-12-18T00:30:00Z, 2026-12-17",   // 02:30 on 12-18 in Cairo
            "2026-12-17T22:30:00Z, 2026-12-17",   // 00:30 on 12-18 in Cairo; the UTC date would give 12-16
            "2026-12-17T21:59:59Z, 2026-12-16"    // 23:59:59 on 12-17 in Cairo, still the 17th
    })
    void run_reconcilesYesterdayInCairoTime(String now, String expectedDay) {
        ReconciliationJob job = new ReconciliationJob(
                serviceWith(recordingFiles()), List.of("ELECTRO"), clockAt(now));

        job.run();

        assertThat(fileRequests).containsExactly("ELECTRO@" + expectedDay);
    }

    @Test
    void run_reconcilesEveryConfiguredBillerInOrder() {
        ReconciliationJob job = new ReconciliationJob(
                serviceWith(recordingFiles()), List.of("ELECTRO", "AQUA"),
                clockAt("2026-12-18T00:30:00Z"));

        job.run();

        assertThat(fileRequests).containsExactly("ELECTRO@2026-12-17", "AQUA@2026-12-17");
    }

    @Test
    void run_oneBillerFails_theOtherBillersAreStillReconciled() {
        SettlementFileProvider files = (billerId, day) -> {
            fileRequests.add(billerId + "@" + day);
            if (billerId.equals("ELECTRO")) {
                throw new IllegalStateException("file store is down");
            }
            return Optional.empty();
        };
        ReconciliationJob job = new ReconciliationJob(
                serviceWith(files), List.of("ELECTRO", "AQUA"), clockAt("2026-12-18T00:30:00Z"));

        assertThatCode(job::run).doesNotThrowAnyException();

        assertThat(fileRequests).containsExactly("ELECTRO@2026-12-17", "AQUA@2026-12-17");
    }
}