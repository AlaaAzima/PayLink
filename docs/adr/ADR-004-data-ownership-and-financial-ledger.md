# ADR-004: Data Ownership and Append-Only Financial Ledger Model

- **Status:** Accepted
- **Date:** 2026-12-18
- **Scope:** Relational Persistence (`V1__initial_schema.sql`, `V2__reconciliation.sql`, SQL Server 2022)
- **Related Requirements:** `FR-3`, `FR-5`, `FR-10`, `FR-12`, `FR-25`, `FR-26`, `NFR-1`, `NFR-5`, Team Decision `Q1`

---

## 1. Context and Problem

PayLink handles real customer money (`EGP`), agent commissions, platform fee income, payment state histories, biller retry metadata, notifications, and audit logs across **19 relational tables** (defined in Flyway `V1__initial_schema.sql` and `V2__reconciliation.sql`).

Key correctness constraints:
1. Balances must **never** be directly overwritten (`FR-5`); `available` and `held` balances must be derived strictly from immutable `ledger_entries`.
2. Concurrent payments against the same wallet must never double-charge or produce negative balances (`NFR-1`, Hard Case #4).
3. Modules must own their own tables and invariants without external modules bypassing validation to write foreign domain rows directly.

---

## 2. Considered Alternatives

### Alternative A: Physical Database per Module (Separate SQL Server Schemas / Instances)
- **Advantages:** Enforces hard physical isolation so modules cannot join or depend on another module's tables.
- **Disadvantages:** Requires 6+ SQL Server databases/connection pools in local Docker Compose (`db` memory footprint explodes beyond laptop capacity), eliminates local ACID transactions between `payments`, `wallets`, `ledger_entries`, and `audit_records`, and conflicts with `NFR-1` synchronous single-wallet locking requirements.

### Alternative B: Shared Mutable Columns Across All Modules (`wallet.balance` Column Updated Everywhere)
- **Advantages:** Simple `UPDATE wallets SET balance = balance - ?` SQL statements.
- **Disadvantages:** Directly violates `FR-5` and Brief §2.3 ("balances are computed from the ledger; you never overwrite a balance directly"), destroys financial traceability if two updates interleave, and loses separation between held and available funds.

### Alternative C: Logical Module-Owned Tables in Shared SQL Server 2022 + Append-Only Ledger (Chosen)
- **Advantages:**
  - Single SQL Server 2022 database managed cleanly by Flyway (`V1` + `V2`) and `hibernate.ddl-auto=validate`.
  - **Strict logical ownership per module:**
    - `AccountsAndWallet` owns `verification_levels`, `wallets`, `customers`, `agents`, `ledger_entries`.
    - `BillerCatalog` owns `BILLERS`, `BILLER_SERVICES`.
    - `payment` owns `payments`, `payment_state_transitions`, `payment_velocity_blocks`.
    - `BillerIntegration` owns `biller_pending_retry`, `biller_callback_receipt`.
    - `FeesAndCommissions` / `admin` own `fee_rules`, `promotions`, `system_configs`.
    - `notification` owns `notifications`.
    - `Reconciliation` owns `settlement_files`, `reconciliation_reports`, `reconciliation_discrepancies`.
    - `audit` owns `audit_records`; `support` owns `refund_requests`.
  - **Cross-module writes** happen **only** through service interfaces (e.g., `PaymentTransactionService` calls `PaymentWalletService.holdFunds(...)` / `WalletLedgerService`, never `LedgerEntryRepository` directly).
- **Disadvantages:**
  - Logical ownership relies on Java package/service boundaries rather than SQL Server per-user schema permissions.
  - `LedgerEntry` (`@Immutable`, `updatable = false`, `@PreUpdate`/`@PreRemove` guards) and `AuditRecord` immutability are enforced at the Java/JPA ORM layer rather than SQL Server `DENY UPDATE/DELETE` triggers.

---

## 3. Decision

Adopt **Single Relational Database (SQL Server 2022) with Logical Per-Module Table Ownership and Append-Only Financial Ledger**:

1. **Flyway Source of Truth:** All 19 tables and unique/foreign-key constraints are versioned in `V1__initial_schema.sql` and `V2__reconciliation.sql`, with Hibernate set to `validate` in both runtime and test profiles.
2. **Derived Wallet Balances (`Q1`):** `wallets` has **no** numeric balance columns; `LedgerBalanceCalculator` derives `availableBalance`, `heldBalance`, and `totalBalance` from grouped `SUM` queries on `ledger_entries` (`BIGDECIMAL`, `HALF_EVEN`, scale `2`).
3. **Database-Backed Concurrency & Idempotency Constraints:**
   - `wallets` row lock via `LockModeType.PESSIMISTIC_WRITE` during every ledger mutation (`WalletRepository.findByIdForUpdate`).
   - `payments` row lock (`findByIdForUpdate`) during hold/biller-result transitions plus unique constraints `uk_payment_idempotency (customer_id, idempotency_key)` and `uk_payment_reference`.
   - Unique idempotency keys across financial/async boundaries: `uk_ledger_event_reference`, `uk_callback_payment_reference`, `uk_notification_payment_channel_outcome`, `uk_settlement_file_biller_day`.

---

## 4. Consequences and Trade-Offs

- **Positive:** Guarantees atomic hold-before-biller and release-on-failure behavior (`Hard Case #4`), eliminates stale balance drift, and keeps local/CI Flyway startup repeatable.
- **Negative / Future Evolution:**
  - Long-lived history tables (`ledger_entries`, `audit_records`, `notifications`) will eventually need archival/partitioning or materialized daily snapshots as transaction volume grows (summing full wallet ledger history per call scales with entry count).
  - Adding SQL `DENY UPDATE, DELETE` permissions for the runtime DB user on `ledger_entries` and `audit_records` is recommended for production hardening.
