package com.example.paylink.Reconciliation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReconciliationReport(LocalDate day, int matchedCount, List<Discrepancy> discrepancies,
                                   List<UnknownResolution> resolutions, BigDecimal totalSettledAmount) {
}