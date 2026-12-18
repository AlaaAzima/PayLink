-- Align all UTC Instant columns with Hibernate SQLServerDialect (DATETIMEOFFSET(7) / Types#TIMESTAMP_UTC)
-- Preserves existing DATETIME2 UTC timestamps by converting them implicitly to +00:00 in SQL Server.
-- LocalDateTime columns (payments, payment_state_transitions, payment_velocity_blocks) intentionally stay DATETIME2(6).

ALTER TABLE wallets ALTER COLUMN created_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE customers ALTER COLUMN blocked_until DATETIMEOFFSET(7) NULL;
ALTER TABLE customers ALTER COLUMN created_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE agents ALTER COLUMN blocked_until DATETIMEOFFSET(7) NULL;
ALTER TABLE agents ALTER COLUMN created_at DATETIMEOFFSET(7) NOT NULL;

DROP INDEX idx_ledger_wallet_occurred ON ledger_entries;
ALTER TABLE ledger_entries ALTER COLUMN occurred_at DATETIMEOFFSET(7) NOT NULL;
CREATE INDEX idx_ledger_wallet_occurred ON ledger_entries(wallet_id, occurred_at);

ALTER TABLE biller_pending_retry ALTER COLUMN next_retry_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE biller_callback_receipt ALTER COLUMN received_at DATETIMEOFFSET(7) NOT NULL;

DROP INDEX idx_notifications_status_retry ON notifications;
DROP INDEX idx_notifications_customer ON notifications;
ALTER TABLE notifications ALTER COLUMN created_at DATETIMEOFFSET(7) NOT NULL;
ALTER TABLE notifications ALTER COLUMN updated_at DATETIMEOFFSET(7) NOT NULL;
ALTER TABLE notifications ALTER COLUMN last_attempt_at DATETIMEOFFSET(7) NULL;
ALTER TABLE notifications ALTER COLUMN next_retry_at DATETIMEOFFSET(7) NULL;
ALTER TABLE notifications ALTER COLUMN sent_at DATETIMEOFFSET(7) NULL;
CREATE INDEX idx_notifications_status_retry ON notifications(status, next_retry_at);
CREATE INDEX idx_notifications_customer ON notifications(customer_id, created_at);

DROP INDEX idx_audit_occurred ON audit_records;
ALTER TABLE audit_records ALTER COLUMN occurred_at_utc DATETIMEOFFSET(7) NOT NULL;
CREATE INDEX idx_audit_occurred ON audit_records(occurred_at_utc);

ALTER TABLE fee_rules ALTER COLUMN updated_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE promotions ALTER COLUMN start_at DATETIMEOFFSET(7) NOT NULL;
ALTER TABLE promotions ALTER COLUMN end_at DATETIMEOFFSET(7) NOT NULL;
ALTER TABLE promotions ALTER COLUMN updated_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE system_configs ALTER COLUMN updated_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE refund_requests ALTER COLUMN requested_at DATETIMEOFFSET(7) NOT NULL;
ALTER TABLE refund_requests ALTER COLUMN decided_at DATETIMEOFFSET(7) NULL;

ALTER TABLE settlement_files ALTER COLUMN uploaded_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE reconciliation_reports ALTER COLUMN generated_at DATETIMEOFFSET(7) NOT NULL;

ALTER TABLE reconciliation_discrepancies ALTER COLUMN detected_at DATETIMEOFFSET(7) NOT NULL;
ALTER TABLE reconciliation_discrepancies ALTER COLUMN reviewed_at DATETIMEOFFSET(7) NULL;
