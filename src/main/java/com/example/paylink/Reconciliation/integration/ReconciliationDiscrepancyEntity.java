package com.example.paylink.Reconciliation.integration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reconciliation_discrepancies")
public class ReconciliationDiscrepancyEntity {

    @Id
    @Column(name = "discrepancy_id", nullable = false, length = 36)
    private String discrepancyId;

    @Column(name = "report_id", nullable = false, length = 36)
    private String reportId;

    @Column(name = "discrepancy_type", nullable = false, length = 40)
    private String discrepancyType;

    @Column(name = "payment_reference", length = 100)
    private String paymentReference;

    @Column(name = "biller_reference", length = 120)
    private String billerReference;

    @Column(name = "detail", nullable = false, length = 500)
    private String detail;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "reviewed_by_support_id", length = 100)
    private String reviewedBySupportId;

    @Column(name = "review_notes", length = 500)
    private String reviewNotes;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected ReconciliationDiscrepancyEntity() {
    }

    public ReconciliationDiscrepancyEntity(
            String reportId,
            String discrepancyType,
            String paymentReference,
            String billerReference,
            String detail) {
        this.discrepancyId = UUID.randomUUID().toString();
        this.reportId = reportId;
        this.discrepancyType = discrepancyType;
        this.paymentReference = paymentReference;
        this.billerReference = billerReference;
        this.detail = detail;
        this.status = "OPEN";
        this.detectedAt = Instant.now();
    }

    public void markReviewed(String supportId, String notes) {
        this.status = "REVIEWED";
        this.reviewedBySupportId = supportId;
        this.reviewNotes = notes;
        this.reviewedAt = Instant.now();
    }

    public String getDiscrepancyId() { return discrepancyId; }
    public String getReportId() { return reportId; }
    public String getDiscrepancyType() { return discrepancyType; }
    public String getPaymentReference() { return paymentReference; }
    public String getBillerReference() { return billerReference; }
    public String getDetail() { return detail; }
    public String getStatus() { return status; }
    public String getReviewedBySupportId() { return reviewedBySupportId; }
    public String getReviewNotes() { return reviewNotes; }
    public Instant getDetectedAt() { return detectedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
}
