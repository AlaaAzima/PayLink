package com.example.paylink.Reconciliation.integration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "reconciliation_reports")
public class ReconciliationReportEntity {

    @Id
    @Column(name = "report_id", nullable = false, length = 36)
    private String reportId;

    @Column(name = "biller_id", nullable = false, length = 100)
    private String billerId;

    @Column(name = "report_date", nullable = false)
    private LocalDate reportDate;

    @Column(name = "matched_count", nullable = false)
    private int matchedCount;

    @Column(name = "discrepancy_count", nullable = false)
    private int discrepancyCount;

    @Column(name = "resolution_count", nullable = false)
    private int resolutionCount;

    @Column(name = "total_settled_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal totalSettledAmount;

    @Column(name = "generated_at", nullable = false)
    private Instant generatedAt;

    protected ReconciliationReportEntity() {
    }

    public ReconciliationReportEntity(
            String billerId,
            LocalDate reportDate,
            int matchedCount,
            int discrepancyCount,
            int resolutionCount,
            BigDecimal totalSettledAmount) {
        this.reportId = UUID.randomUUID().toString();
        this.billerId = billerId;
        this.reportDate = reportDate;
        this.matchedCount = matchedCount;
        this.discrepancyCount = discrepancyCount;
        this.resolutionCount = resolutionCount;
        this.totalSettledAmount = totalSettledAmount;
        this.generatedAt = Instant.now();
    }

    public String getReportId() { return reportId; }
    public String getBillerId() { return billerId; }
    public LocalDate getReportDate() { return reportDate; }
    public int getMatchedCount() { return matchedCount; }
    public int getDiscrepancyCount() { return discrepancyCount; }
    public int getResolutionCount() { return resolutionCount; }
    public BigDecimal getTotalSettledAmount() { return totalSettledAmount; }
    public Instant getGeneratedAt() { return generatedAt; }
}
