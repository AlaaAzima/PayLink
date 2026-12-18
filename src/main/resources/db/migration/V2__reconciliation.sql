-- Reconciliation tables (FR-26, Hard Case #7)

CREATE TABLE settlement_files (
    settlement_file_id VARCHAR(36) NOT NULL PRIMARY KEY,
    biller_id VARCHAR(100) NOT NULL,
    settlement_day DATE NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    csv_content VARCHAR(MAX) NOT NULL,
    uploaded_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_settlement_file_biller_day UNIQUE (biller_id, settlement_day)
);

CREATE TABLE reconciliation_reports (
    report_id VARCHAR(36) NOT NULL PRIMARY KEY,
    biller_id VARCHAR(100) NOT NULL,
    report_date DATE NOT NULL,
    matched_count INT NOT NULL,
    discrepancy_count INT NOT NULL,
    resolution_count INT NOT NULL,
    total_settled_amount DECIMAL(19, 2) NOT NULL,
    generated_at DATETIME2(6) NOT NULL
);
CREATE INDEX idx_recon_reports_biller_date ON reconciliation_reports(biller_id, report_date);

CREATE TABLE reconciliation_discrepancies (
    discrepancy_id VARCHAR(36) NOT NULL PRIMARY KEY,
    report_id VARCHAR(36) NOT NULL,
    discrepancy_type VARCHAR(40) NOT NULL,
    payment_reference VARCHAR(100) NULL,
    biller_reference VARCHAR(120) NULL,
    detail VARCHAR(500) NOT NULL,
    status VARCHAR(30) NOT NULL,
    reviewed_by_support_id VARCHAR(100) NULL,
    review_notes VARCHAR(500) NULL,
    detected_at DATETIME2(6) NOT NULL,
    reviewed_at DATETIME2(6) NULL,
    CONSTRAINT fk_recon_disc_report FOREIGN KEY (report_id) REFERENCES reconciliation_reports(report_id)
);
CREATE INDEX idx_recon_disc_status ON reconciliation_discrepancies(status);
