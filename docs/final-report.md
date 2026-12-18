# PayLink — Phase 2 Final Technical Report

**Project:** PayLink Digital Wallet & Utility Bill-Payment Backend  
**Tech Stack:** Java 21, Spring Boot 4.2.0, Microsoft SQL Server 2022, Flyway, RabbitMQ 3.13, OpenAPI 3, Docker & Docker Compose, GitHub Actions, JUnit 5, JaCoCo, Checkstyle  
**Branch / Target Release:** `feat/phase2-remaining-deliverables` → PR to `main` (Tag: `final`)  
**Team Roles *(Complete names for final PDF)*:** Requirements & Product Lead: `___` | Architecture Lead: `___` | Quality & DevOps Lead: `___`

---

## 1. System Overview

PayLink is an Egyptian digital wallet and utility bill-payment backend supporting direct mobile customers and walk-in retail **Agents** across four core business capabilities:

1. **Digital Wallet & Append-Only Ledger (`FR-1`–`FR-5`):** Customer (`BASIC`: `5,000.00 EGP/day`, `VERIFIED`: `30,000.00 EGP/day`) and Agent onboarding, EGP wallets with derived `available`/`held`/`total` balances, simulated card and agent cash top-ups, pessimistic-locked holds, final charges, releases, and refunds.
2. **Heterogeneous Bill Inquiries & Payments (`FR-6`–`FR-15`):** Admin-managed biller catalog and protocol-isolated adapters for **ElectroCo v2** (REST/JSON, piasters, HMAC-SHA256), **AquaCo** (SOAP/XML), and **TopUpNet** (async REST + idempotent webhook callback), backed by an 8-state deterministic payment engine (`PaymentState`), `10s` live timeouts, and scheduled `UNKNOWN` status re-queries (`1m`, `5m`, `15m`). **NetCo** batch CSV (`FR-15`) is explicitly optional in the Student Brief and remains unimplemented.
3. **Fees, Commissions, Fraud & Governance (`FR-16`–`FR-28`):** Dynamic fee rules (`2.50 EGP` fixed, `1.5%` min `1.00 EGP` mobile top-up, `2.00/4.00 EGP` tiered internet, zero-fee promotions), `40%` agent commission with `HALF_EVEN` rounding and refund clawback, a 4-stage fraud check chain (`>5` attempts/`60s` → `10m` block), append-only audit logs (`audit_records`), live Admin config updates, and Support manual account blocks/refund approvals.
4. **Async Notifications & Nightly Reconciliation (`FR-22`, `FR-23`, `FR-26`):** Event-driven SMS/Push/Email dispatch with `1 + 3` retries (`UNDELIVERED` terminal state) and daily CSV settlement reconciliation (`01:00 Africa/Cairo` + on-demand REST endpoints) routing discrepancies (`STATUS_MISMATCH`, `AMOUNT_MISMATCH`) to Support review.

---

## 2. Architecture and Evolution

PayLink started as a **Modular Monolith** with explicit Spring/hexagonal port interfaces (`ADR-002`) over a **19-table** relational schema (`V1__initial_schema.sql`, `V2__reconciliation.sql`) in SQL Server 2022 (`ADR-004`). To isolate payment row locks from slow or timing-out billers, `PaymentServiceImpl` splits execution into short transactions (`preparePayment` → `holdFundsAndSend` → external HTTP outside any DB transaction → `applyBillerResult`).

Per Brief §3.4, **Notifications** and **Reconciliation** evolved from in-process Spring events (`ADR-001`) to **RabbitMQ** (`rabbitmq:3.13-management-alpine` in `docker-compose.yml`, documented in `ADR-003`):

- `paylink.events` (`TopicExchange`) distributes committed `PaymentOutcomeEvent` (`payment.outcome`) and `ReconciliationCompleted` (`reconciliation.completed`) messages serialized via `JacksonJsonMessageConverter`.
- Durable queues (`paylink.notifications.payment-outcome.queue`, `paylink.reconciliation.completed.queue`) bind to `paylink.events.dlx` dead-letter queues (`.dlq`) with 3 consumer retry attempts before dead-lettering.
- Quality trade-offs across **Performance**, **Availability**, and **Modifiability** are analyzed in `docs/architecture-quality-analysis.md`.

---

## 3. Implemented Modules & Endpoints

All modules reside under `src/main/java/com/example/paylink/` with 55+ REST endpoints documented at `/swagger-ui/index.html` (`/v3/api-docs`), plus an interactive Web Console at `/` (`static/index.html`) and Actuator health at `/actuator/health`:

| Package | Primary Responsibility |
| :--- | :--- |
| `AccountsAndWallet` | Customers, Agents, Verification Tiers, Wallets, Immutable `LedgerEntry`, `PESSIMISTIC_WRITE` holds/top-ups/refunds |
| `BillerCatalog` | `BILLERS` & `BILLER_SERVICES` CRUD, required fields validation, min/max payment bounds |
| `BillerIntegration` | `BillerAdapter` implementations (`ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`), retry & callback handlers |
| `FeesAndCommissions` | `FeeStrategy` (`Fixed`, `Percentage`, `Tiered`), `PromotionPolicy`, `CommissionCalculator` |
| `fraud` | `FraudCheckService` + `Blocked -> Velocity -> Amount -> Daily` chain & `FraudProperties` |
| `payment` | `PaymentServiceImpl`, `PaymentTransactionService`, `PaymentLifecycleService`, `PaymentState`, idempotency |
| `notification` | `NotificationServiceImpl`, templates, `NotificationChannelSender` mocks, `FR-23` retry scheduler |
| `Reconciliation` | `ReconciliationEngine`, `CsvSettlementParser`, `ReconciliationJob`, `ReconciliationOperationsService` |
| `messaging` | Shared RabbitMQ exchanges, queues, DLQs, bindings, and `JacksonJsonMessageConverter` |
| `audit`, `admin`, `support` | Append-only `AuditLogService`, runtime fee/limit/promotion config, daily totals, Support blocks/refunds |

---

## 4. Design Patterns Applied

Detailed code walkthroughs, before/after Git evidence, mapping table, and rejected AI critiques are documented in [`docs/design-patterns-accounts-wallet-notifications.md`](design-patterns-accounts-wallet-notifications.md):

1. **Adapter & Registry/Factory:** `BillerAdapter` (`ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`) + `BillerIntegrationService#adapterFor` plus cross-module ports (`BillerIntegrationPaymentAdapter`, `BillerCatalogPaymentAdapter`, `PaymentFeeCalculator`, `PaymentReconciliationAdapter`).
2. **Strategy:** `FeeStrategy` (`FixedFeeStrategy`, `PercentageFeeStrategy`, `TieredFeeStrategy`) resolved by `FeeStrategyResolver`, and `NotificationChannelSender` (`SMS`, `PUSH`, `EMAIL` mocks) selected via `EnumMap`.
3. **State + Factory:** `PaymentState` (`InitiatedState`..`RefundedState`) + `PaymentStateFactory` invoked by `PaymentLifecycleService` to enforce exact Brief §2.5 transitions (`FR-11`).
4. **Chain of Responsibility:** `FraudCheckHandler` (`BlockedAccountHandler -> VelocityLimitHandler -> AmountLimitHandler -> DailyLimitHandler`) in `FraudCheckService`.
5. **Observer (Broker-Evolved):** `@TransactionalEventListener(AFTER_COMMIT, fallbackExecution=false)` → `RabbitPaymentOutcomePublisher`/`Consumer` & `RabbitReconciliationEventPublisher`/`Consumer` (with conditional in-process listeners for non-broker H2 test runs). *(Note: Brief §3.4's suggested `Command` retries are intentionally implemented as persistent JPA retry records + `@Scheduled` pollers rather than `Command` objects.)*
6. **Non-GoF Financial Architecture:** **Append-Only Ledger Architecture** (`Wallet` has no mutable balance column; `LedgerBalanceCalculator` derives balances from immutable `LedgerEntry` rows).

---

## 5. Testing, TDD Evidence & Code Coverage

### TDD Commit Evidence
Git history preserves red-green feature commits (`f54a4fb` → `938135f` Fee Strategies, `32a830a` → `b46b689` Promotion Waiver, `13eb360` → `11b2fd4` Agent Commission).

### Brief §2.7 Hard Cases Coverage
- **HC #1 Duplicate idempotency key:** `HardCasesAndWebUiIntegrationTest#hardCase1_duplicateIdempotencyKeyChargesOnce`, `PaymentTransactionServiceTest`
- **HC #2 Slow ElectroCo (>10s) → `UNKNOWN` with funds held:** `HardCasesAndWebUiIntegrationTest#hardCase2_slowElectroCoBecomesUnknownAndKeepsMoneyHeld`
- **HC #3 AquaCo refusal → `FAILED` → `REFUNDED` + SMS:** `HardCasesAndWebUiIntegrationTest#hardCase3_aquaCoRefusalReleasesHoldAndSendsFailureSmsWithClearReason`
- **HC #4 Concurrent payments on single wallet:** `ConcurrentPaymentWalletIntegrationTest`, `WalletLedgerIntegrationTest`
- **HC #5 SMS provider down → payment stays completed, `1+3` retries → `UNDELIVERED`:** `NotificationIntegrationTest`, `NotificationServiceImplTest`
- **HC #6 TopUpNet duplicate callback ignored:** `HardCasesAndWebUiIntegrationTest#hardCase6_topUpNetDuplicateCallbackCompletesOnceAndIgnoresSecond`
- **HC #7 Nightly CSV mismatch flagged for Support:** `ReconciliationEndToEndIntegrationTest#hardCase7_failedPaymentListedAsPaidInSettlementIsFlaggedForSupportReview`
- **HC #8 New/updated biller isolated to integration & config:** `ElectroCoAdapterTest` + zero changes outside integration in ElectroCo v2

### Measured Test & Coverage Results (`.\mvnw.cmd clean test "-Dmaven.compiler.release=17" checkstyle:check jacoco:check`)
- **Automated Tests:** **`446` passed, `0` failed, `0` errors, `0` skipped** (running on H2 `MODE=MSSQLServer` + Flyway `V1`/`V2`, JDK `17.0.18` with `-Dmaven.compiler.release=17`).
- **Checkstyle (`google_checks.xml`):** **`0` violations**.
- **JaCoCo (`262` classes analyzed):**
  - **Overall PayLink Bundle:** **`80.93%` Line Coverage** (`3,819 / 4,719`, exceeds `70%` `NFR-6` threshold — `jacoco:check` **PASSED**), `78.39%` Instruction, `60.49%` Branch, `81.46%` Method, `94.27%` Class.
  - **Accounts & Wallet:** `91.58%` Line (`859 / 938`), `90.32%` Instruction, `100.00%` Class (`50/50`).
  - **Notifications:** `93.60%` Line (`512 / 547`), `93.83%` Instruction, `100.00%` Class (`27/27`).
  - **Messaging (RabbitMQ adapters):** `100.00%` Line (`68 / 68`).

---

## 6. Performance Testing (`NFR-2`)

A k6 load test targeting `100 payments/sec for 60s` (`6,000` requests against `POST /api/payments` + `ElectroCo` mock) was authored in `performance/k6/paylink-nfr2-load-test.js` using a `1,500`-customer wallet pool so individual customer requests stay under the `5` attempts/`60s` fraud limit.

- **Status:** **NOT VERIFIED** in this environment (`k6` CLI and a running Docker Engine daemon were not available during report generation; see `docs/performance-nfr2-results.md` for exact run commands and placeholders to fill after live execution).

---

## 7. CI/CD, Deployment & Cloud Comparison

- **CI Pipeline (`.github/workflows/ci.yml`):** Runs Checkstyle, `clean test jacoco:check` (`>= 70%` line gate), uploads JaCoCo HTML/XML artifacts, validates `docker compose config --quiet`, and builds both `paylink-backend` and `paylink-mock-billers` Docker images.
- **Local Deployment & Rollback (`.github/workflows/deploy-local.yml`, `docs/deployment-and-rollback.md`):** Automated self-hosted runner workflow (gated on `SELF_HOSTED_DEPLOY_ENABLED=true` / `workflow_dispatch`), tagging `:previous` image before `docker compose up -d` and polling `/actuator/health` until `"status":"UP"`, paired with documented container/Flyway rollback limits.
- **Deployment Comparison (`docs/deployment-comparison.md`):** Compares Local Docker Compose (\$0/mo) vs Cloud VM (~\$80–\$160/mo approx.) vs Managed Container Service + Multi-AZ SQL/RabbitMQ (~\$250–\$550+/mo approx.).

---

## 8. Key Architectural Decisions & AI Lessons

- **Decisions:** `ADR-001` (Transactional `AFTER_COMMIT` Notifications), `ADR-002` (Modular Monolith + Ports), `ADR-003` (RabbitMQ Broker Evolution), `ADR-004` (SQL Server 2022 + Append-Only Ledger), and Requirements `Q1`–`Q12` (`docs/requirements.md`).
- **AI Lessons (`docs/Prompts/prompt-log.md`):** Across `15` currently logged prompt entries (`10` accepted, `5` fixed/rejected during drafting, pending final team prompt-log additions), AI accelerated DTO/repository/test scaffolding and Swagger/Flyway boilerplate, but repeatedly required human rejection on domain invariants: inventing non-brief state names (`PENDING`), bypassing `FAILED -> REFUNDED` release rules, failing to test `HALF_UP` vs `HALF_EVEN` fee rounding boundaries, placing fraud velocity checks after daily/amount gates, and assuming Spring Boot 3 `jackson2` / `starter-amqp` coordinates on Spring Boot 4.2.0.

---

## 9. Known Limitations

1. **JDK & Database Scope in CLI Verification:** Automated Maven checks ran on JDK `17.0.18` (`-Dmaven.compiler.release=17`) and H2 (`MODE=MSSQLServer`); full JDK 21 runtime + live SQL Server 2022 / RabbitMQ container verification via `docker compose up --build` and k6 NFR-2 benchmark require running Docker Desktop.
2. **External Provider Integration & Customer Contacts:** Notification channels use mock providers (`paylink.notifications.providers.mode=mock`) and mock recipient strings because `Customer` has no phone/email/device-token columns yet.
3. **Self-Hosted Runner & Outbox:** Automated CD awaits self-hosted runner setup on the team host; post-commit broker publishing retains a small crash window prior to adding a DB Transactional Outbox.
4. **Optional NetCo:** Batch CSV integration (`§2.4`) remains unimplemented as permitted by `FR-15`.

---

## 10. ElectroCo v2 Change Request Summary

**Requirement (`Brief §2.4`):** Support ElectroCo's new API (renamed fields `meterNo` / `txReference` / `billRef` / `billerTxId` / `paymentState`, amounts converted to integer **piasters**, and HMAC-SHA256 `X-ElectroCo-Signature` + `X-ElectroCo-Timestamp` headers) without modifying core modules.

**Verified Git Diff (`c534deb`):** Only **Biller Integration**, **configuration**, and the **independent mock server** changed for ElectroCo v2:
1. `src/main/java/com/example/paylink/BillerIntegration/adapter/ElectroCoAdapter.java` — migrated endpoints to `/api/v2/inquiry`, `/api/v2/payments`, `/api/v2/payments/{ref}`, added `toPiasters(...)` (`movePointRight(2)`), `BigDecimal.valueOf(duePiasters, 2)`, and `sign(...)` HMAC-SHA256 signing.
2. `src/main/java/com/example/paylink/BillerIntegration/config/BillerIntegrationProperties.java` & `src/main/resources/application.properties` — added `signingSecret` (`ELECTROCO_SIGNING_SECRET`, default `electroco-v2-shared-secret`).
3. `mock-billers/src/main/java/com/example/paylink/mockbiller/MockBillerServer.java` — added `/api/v2/*` endpoints and `verifyElectroV2Signature(...)`.
4. `src/test/java/com/example/paylink/BillerIntegration/adapter/ElectroCoAdapterTest.java` — unit tests verifying v2 field names, piaster math, and HMAC rejection (`401` on invalid signature).

**Zero lines changed** in `PaymentServiceImpl`, `PaymentTransactionService`, `AccountsAndWallet`, `FeesAndCommissions`, `fraud`, `BillerCatalog`, or `notification` for ElectroCo's v2 protocol contract, confirming `NFR-4` modifiability.
