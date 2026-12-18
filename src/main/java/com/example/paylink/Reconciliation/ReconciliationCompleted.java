package com.example.paylink.Reconciliation;

import java.time.LocalDate;

public record ReconciliationCompleted(String billerId, LocalDate day, int matchedCount, int discrepancyCount) {
}