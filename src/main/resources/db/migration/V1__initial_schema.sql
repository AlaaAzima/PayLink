-- PayLink Initial Relational Schema (SQL Server 2022 & H2 MSSQLServer compatible)

CREATE TABLE verification_levels (
    verification_level_id VARCHAR(36) NOT NULL PRIMARY KEY,
    name VARCHAR(30) NOT NULL,
    daily_limit DECIMAL(19, 2) NOT NULL,
    CONSTRAINT uk_verification_levels_name UNIQUE (name)
);

CREATE TABLE wallets (
    wallet_id VARCHAR(36) NOT NULL PRIMARY KEY,
    owner_type VARCHAR(20) NOT NULL,
    owner_id VARCHAR(100) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    created_at DATETIME2(6) NOT NULL,
    version BIGINT NOT NULL,
    CONSTRAINT uk_wallets_owner UNIQUE (owner_type, owner_id)
);

CREATE TABLE customers (
    customer_id VARCHAR(36) NOT NULL PRIMARY KEY,
    identifier VARCHAR(100) NOT NULL,
    account_status VARCHAR(20) NOT NULL,
    blocked_until DATETIME2(6) NULL,
    block_reason VARCHAR(255) NULL,
    verification_level_id VARCHAR(36) NOT NULL,
    wallet_id VARCHAR(36) NOT NULL,
    created_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_customers_identifier UNIQUE (identifier),
    CONSTRAINT uk_customers_wallet UNIQUE (wallet_id),
    CONSTRAINT fk_customers_verification FOREIGN KEY (verification_level_id) REFERENCES verification_levels(verification_level_id),
    CONSTRAINT fk_customers_wallet FOREIGN KEY (wallet_id) REFERENCES wallets(wallet_id)
);

CREATE TABLE agents (
    agent_id VARCHAR(36) NOT NULL PRIMARY KEY,
    terminal_id VARCHAR(100) NOT NULL,
    account_status VARCHAR(20) NOT NULL,
    blocked_until DATETIME2(6) NULL,
    block_reason VARCHAR(255) NULL,
    merchant_tier VARCHAR(50) NOT NULL,
    wallet_id VARCHAR(36) NOT NULL,
    created_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_agents_terminal UNIQUE (terminal_id),
    CONSTRAINT uk_agents_wallet UNIQUE (wallet_id),
    CONSTRAINT fk_agents_wallet FOREIGN KEY (wallet_id) REFERENCES wallets(wallet_id)
);

CREATE TABLE ledger_entries (
    entry_id VARCHAR(36) NOT NULL PRIMARY KEY,
    wallet_id VARCHAR(36) NOT NULL,
    entry_type VARCHAR(30) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    payment_id VARCHAR(64) NULL,
    payment_reference VARCHAR(100) NULL,
    event_reference VARCHAR(150) NOT NULL,
    description VARCHAR(255) NULL,
    occurred_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_ledger_event_reference UNIQUE (event_reference),
    CONSTRAINT fk_ledger_wallet FOREIGN KEY (wallet_id) REFERENCES wallets(wallet_id)
);
CREATE INDEX idx_ledger_wallet_occurred ON ledger_entries(wallet_id, occurred_at);
CREATE INDEX idx_ledger_payment_ref ON ledger_entries(payment_reference);

CREATE TABLE BILLERS (
    biller_id VARCHAR(255) NOT NULL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    integration_protocol VARCHAR(255) NOT NULL,
    enabled BIT NOT NULL
);

CREATE TABLE BILLER_SERVICES (
    service_id VARCHAR(255) NOT NULL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    required_input_fields VARCHAR(255) NOT NULL,
    min_payment DECIMAL(19, 2) NULL,
    max_payment DECIMAL(19, 2) NULL,
    inquiry_supported BIT NOT NULL,
    enabled BIT NOT NULL,
    biller_id VARCHAR(255) NOT NULL,
    CONSTRAINT fk_biller_services_biller FOREIGN KEY (biller_id) REFERENCES BILLERS(biller_id)
);

CREATE TABLE payments (
    payment_id VARCHAR(36) NOT NULL PRIMARY KEY,
    payment_reference VARCHAR(36) NOT NULL,
    customer_id VARCHAR(255) NOT NULL,
    agent_id VARCHAR(255) NULL,
    wallet_id VARCHAR(36) NULL,
    biller_id VARCHAR(255) NOT NULL,
    biller_name VARCHAR(120) NULL,
    biller_service_id VARCHAR(255) NOT NULL,
    service_name VARCHAR(120) NULL,
    bill_inquiry_id VARCHAR(255) NULL,
    customer_inputs VARCHAR(4000) NULL,
    request_fingerprint VARCHAR(64) NULL,
    state VARCHAR(30) NOT NULL,
    principal_amount DECIMAL(19, 2) NOT NULL,
    service_fee DECIMAL(19, 2) NOT NULL,
    total_amount DECIMAL(19, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL,
    failure_reason VARCHAR(500) NULL,
    biller_reference VARCHAR(120) NULL,
    biller_response_code VARCHAR(120) NULL,
    biller_response_message VARCHAR(500) NULL,
    retry_count INT NOT NULL,
    next_retry_at DATETIME2(6) NULL,
    version BIGINT NOT NULL,
    created_at DATETIME2(6) NOT NULL,
    updated_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_payment_reference UNIQUE (payment_reference),
    CONSTRAINT uk_payment_idempotency UNIQUE (customer_id, idempotency_key)
);

CREATE TABLE payment_state_transitions (
    transition_id VARCHAR(36) NOT NULL PRIMARY KEY,
    payment_id VARCHAR(36) NOT NULL,
    from_state VARCHAR(30) NULL,
    to_state VARCHAR(30) NOT NULL,
    reason VARCHAR(500) NULL,
    actor_id VARCHAR(255) NULL,
    occurred_at DATETIME2(6) NOT NULL,
    CONSTRAINT fk_transitions_payment FOREIGN KEY (payment_id) REFERENCES payments(payment_id)
);

CREATE TABLE payment_velocity_blocks (
    block_id VARCHAR(36) NOT NULL PRIMARY KEY,
    account_id VARCHAR(36) NOT NULL,
    blocked_until DATETIME2(6) NOT NULL,
    reason VARCHAR(255) NULL,
    created_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_velocity_account UNIQUE (account_id)
);

CREATE TABLE biller_pending_retry (
    payment_reference VARCHAR(100) NOT NULL PRIMARY KEY,
    biller_id VARCHAR(100) NOT NULL,
    service_id VARCHAR(100) NOT NULL,
    biller_name VARCHAR(40) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    input_fields_json VARCHAR(4000) NOT NULL,
    attempts_made INT NOT NULL,
    next_retry_at DATETIME2(6) NOT NULL,
    active BIT NOT NULL,
    awaiting_reconciliation BIT NOT NULL
);

CREATE TABLE biller_callback_receipt (
    event_id VARCHAR(150) NOT NULL PRIMARY KEY,
    payment_reference VARCHAR(100) NOT NULL,
    outcome VARCHAR(20) NOT NULL,
    reason VARCHAR(500) NULL,
    received_at DATETIME2(6) NOT NULL,
    forwarded BIT NOT NULL,
    CONSTRAINT uk_callback_payment_reference UNIQUE (payment_reference)
);

CREATE TABLE notifications (
    notification_id VARCHAR(36) NOT NULL PRIMARY KEY,
    event_id VARCHAR(64) NOT NULL,
    payment_id VARCHAR(64) NOT NULL,
    payment_reference VARCHAR(100) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    outcome VARCHAR(30) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    recipient VARCHAR(150) NOT NULL,
    subject VARCHAR(200) NULL,
    message_body VARCHAR(1000) NOT NULL,
    delivery_attempts INT NOT NULL,
    retry_count INT NOT NULL,
    message_reference VARCHAR(150) NULL,
    last_error VARCHAR(255) NULL,
    created_at DATETIME2(6) NOT NULL,
    updated_at DATETIME2(6) NOT NULL,
    last_attempt_at DATETIME2(6) NULL,
    next_retry_at DATETIME2(6) NULL,
    sent_at DATETIME2(6) NULL,
    CONSTRAINT uk_notification_payment_channel_outcome UNIQUE (payment_id, channel, outcome)
);
CREATE INDEX idx_notifications_status_retry ON notifications(status, next_retry_at);
CREATE INDEX idx_notifications_customer ON notifications(customer_id, created_at);

CREATE TABLE audit_records (
    audit_id VARCHAR(36) NOT NULL PRIMARY KEY,
    actor_id VARCHAR(100) NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    action_type VARCHAR(60) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id VARCHAR(100) NOT NULL,
    amount DECIMAL(19, 2) NULL,
    previous_value VARCHAR(1000) NULL,
    new_value VARCHAR(1000) NULL,
    reason VARCHAR(500) NOT NULL,
    occurred_at_utc DATETIME2(6) NOT NULL
);
CREATE INDEX idx_audit_entity ON audit_records(entity_type, entity_id);
CREATE INDEX idx_audit_actor ON audit_records(actor_id);
CREATE INDEX idx_audit_occurred ON audit_records(occurred_at_utc);

CREATE TABLE fee_rules (
    fee_rule_id VARCHAR(50) NOT NULL PRIMARY KEY,
    service_category VARCHAR(60) NOT NULL,
    calculation_type VARCHAR(30) NOT NULL,
    fixed_amount DECIMAL(19, 2) NULL,
    percentage_rate DECIMAL(19, 4) NULL,
    minimum_fee DECIMAL(19, 2) NULL,
    tier_threshold DECIMAL(19, 2) NULL,
    tier_amount DECIMAL(19, 2) NULL,
    updated_by_admin_id VARCHAR(100) NULL,
    updated_at DATETIME2(6) NOT NULL,
    CONSTRAINT uk_fee_rules_category UNIQUE (service_category)
);

CREATE TABLE promotions (
    promotion_id VARCHAR(50) NOT NULL PRIMARY KEY,
    biller_id VARCHAR(100) NOT NULL,
    start_at DATETIME2(6) NOT NULL,
    end_at DATETIME2(6) NOT NULL,
    active BIT NOT NULL,
    updated_by_admin_id VARCHAR(100) NULL,
    updated_at DATETIME2(6) NOT NULL
);

CREATE TABLE system_configs (
    config_key VARCHAR(100) NOT NULL PRIMARY KEY,
    config_value VARCHAR(500) NOT NULL,
    updated_by_admin_id VARCHAR(100) NULL,
    updated_at DATETIME2(6) NOT NULL
);

CREATE TABLE refund_requests (
    refund_request_id VARCHAR(36) NOT NULL PRIMARY KEY,
    payment_id VARCHAR(36) NOT NULL,
    payment_reference VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(30) NOT NULL,
    approved_by_support_id VARCHAR(100) NULL,
    decision_reason VARCHAR(500) NULL,
    requested_at DATETIME2(6) NOT NULL,
    decided_at DATETIME2(6) NULL
);
