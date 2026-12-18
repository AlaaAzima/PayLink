-- Performance indexes for NFR-2 (100 req/sec sustained throughput) without altering behavior.
-- Compatible with both SQL Server 2022 and H2 MSSQLServer mode.

CREATE INDEX idx_payments_customer_created_state
    ON payments(customer_id, created_at, state, principal_amount);

CREATE INDEX idx_ledger_wallet_entry_type
    ON ledger_entries(wallet_id, entry_type, amount);

CREATE INDEX idx_transitions_payment
    ON payment_state_transitions(payment_id, occurred_at);
