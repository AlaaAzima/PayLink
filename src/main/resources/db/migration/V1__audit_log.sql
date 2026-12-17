CREATE TABLE audit_records (
    audit_id VARCHAR(36) NOT NULL PRIMARY KEY,
    actor_id VARCHAR(100) NOT NULL,
    actor_role VARCHAR(50) NOT NULL,
    action_type VARCHAR(100) NOT NULL,
    target_entity_id VARCHAR(100) NOT NULL,
    occurred_at DATETIME2 NOT NULL,
    reason VARCHAR(1000) NOT NULL
);

CREATE INDEX idx_audit_target_occurred
    ON audit_records (target_entity_id, occurred_at);
