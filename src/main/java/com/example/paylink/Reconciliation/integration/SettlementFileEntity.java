package com.example.paylink.Reconciliation.integration;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
        name = "settlement_files",
        uniqueConstraints = {
            @UniqueConstraint(name = "uk_settlement_file_biller_day", columnNames = {"biller_id", "settlement_day"})
        }
)
public class SettlementFileEntity {

    @Id
    @Column(name = "settlement_file_id", nullable = false, length = 36)
    private String settlementFileId;

    @Column(name = "biller_id", nullable = false, length = 100)
    private String billerId;

    @Column(name = "settlement_day", nullable = false)
    private LocalDate settlementDay;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "csv_content", nullable = false, length = 100000)
    private String csvContent;

    @Column(name = "uploaded_at", nullable = false)
    private Instant uploadedAt;

    protected SettlementFileEntity() {
    }

    public SettlementFileEntity(String billerId, LocalDate settlementDay, String fileName, String csvContent) {
        this.settlementFileId = UUID.randomUUID().toString();
        this.billerId = billerId;
        this.settlementDay = settlementDay;
        this.fileName = fileName;
        this.csvContent = csvContent;
        this.uploadedAt = Instant.now();
    }

    public void replaceContent(String fileName, String csvContent) {
        this.fileName = fileName;
        this.csvContent = csvContent;
        this.uploadedAt = Instant.now();
    }

    public String getSettlementFileId() { return settlementFileId; }
    public String getBillerId() { return billerId; }
    public LocalDate getSettlementDay() { return settlementDay; }
    public String getFileName() { return fileName; }
    public String getCsvContent() { return csvContent; }
    public Instant getUploadedAt() { return uploadedAt; }
}
