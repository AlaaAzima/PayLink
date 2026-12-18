# ADR-002: Architecture Style — Modular Monolith with Port/Adapter Boundaries and Event-Driven Evolution

- **Status:** Accepted
- **Date:** 2026-12-18
- **Scope:** PayLink System-Wide Architecture (`com.example.paylink.*`)
- **Related Requirements:** Student Brief §3.1, §3.4, Phase 2 Deliverable #4, `NFR-1`, `NFR-3`, `NFR-4`

---

## 1. Context and Problem

PayLink must orchestrate tightly coordinated financial and operational flows across at least eight logical domains:

1. `AccountsAndWallet` (Customers, Agents, Wallets, Append-Only Ledger)
2. `BillerCatalog` (Billers, Services, Dynamic Fields, Min/Max Bounds)
3. `BillerIntegration` (ElectroCo v2 REST/HMAC, AquaCo SOAP/XML, TopUpNet Async REST, Retry Scheduler)
4. `FeesAndCommissions` (Fixed, Percentage, Tiered Strategies, Promotions, 40% Agent Commission)
5. `fraud` (Blocked Account, Velocity, Single & Daily Limit Chain)
6. `payment` (Orchestration, State Machine, Split Transactions, Idempotency)
7. `notification` (SMS, Push, Email, Retries, Templates)
8. `Reconciliation` (Settlement CSV Parsing, Discrepancies, Unknown Payment Resolution)
9. Cross-cutting `audit`, `admin`, and `support` modules

The Student Brief §3.4 specifically instructs teams to build a **layered/hexagonal modular monolith first** and then **evolve Notifications and Reconciliation toward an event-driven or service-based style** running under Docker Compose.

We needed an architectural style that preserves atomic financial invariants (`NFR-1`: zero double charges, zero negative balances), isolates external biller protocol churn (`NFR-4` + ElectroCo v2 change request), supports `100 TPS` throughput (`NFR-2`), and keeps deployment manageable inside a single university team repository.

---

## 2. Considered Alternatives

### Alternative A: Distributed Microservices (Independent Spring Boot Service + Schema per Domain)
- **Advantages:**
  - Independent deployment and horizontal scaling per domain (e.g., scaling `BillerIntegration` or `Notifications` separately).
  - Physical database and runtime fault isolation between services.
- **Disadvantages:**
  - Requires distributed transactions or complex Saga/compensation choreography across `payment`, `AccountsAndWallet`, `FeesAndCommissions`, `fraud`, and `audit` just to authorize and hold funds for one payment (`352.50 EGP`).
  - Introduces network latency and partial-failure modes inside the hot synchronous payment preparation path (`NFR-2` target: `100 TPS`).
  - Heavy operational complexity (service discovery, 8+ Dockerfiles/CI builds, distributed tracing) out of proportion for a 3-week project timeline.

### Alternative B: Traditional Unstructured Layered Monolith (Shared Controllers → Shared Services → Shared Tables)
- **Advantages:**
  - Fastest initial scaffolding with zero port interfaces or module packages.
  - Direct SQL joins across any tables without service adapters.
- **Disadvantages:**
  - Allows `payment` or `support` services to mutate `wallets` or `BillerIntegration` DTOs directly, violating `FR-5` and `NFR-4`.
  - Causes biller API changes (like ElectroCo v2 piasters and HMAC signing) to leak into core payment logic.
  - Makes isolated domain unit testing (`NFR-6`: `>= 70%` coverage) difficult without booting the entire application context.

### Alternative C: Modular Monolith with Hexagonal Port/Adapter Boundaries + Event-Driven Broker Evolution (Chosen)
- **Advantages:**
  - Strict package-level module boundaries (`AccountsAndWallet`, `BillerCatalog`, `BillerIntegration`, `FeesAndCommissions`, `fraud`, `payment`, `notification`, `Reconciliation`, `audit`, `admin`, `support`) with explicit port interfaces (`BillerPaymentPort`, `PaymentCatalogPort`, `PaymentFeePort`, `PaymentWalletService`, `PaymentResultPort`, `InternalPaymentProvider`, `UnknownPaymentResolver`).
  - Allows ACID local database transactions within split payment phases (`preparePayment` → `holdFundsAndSend` → external HTTP outside TX → `applyBillerResult`) while offloading `Notifications` and `Reconciliation` completion events to RabbitMQ (`ADR-003`).
  - Domain logic (`FeesAndCommissions`, `fraud`, `ReconciliationEngine`, `LedgerBalanceCalculator`, `PaymentState`) stays framework-light and fast to unit test.
- **Disadvantages:**
  - Module boundaries are enforced primarily by Java package discipline and code review rather than compile-time OS process boundaries or ArchUnit fitness functions.
  - All modules share a single JVM heap and SQL Server 2022 connection pool unless further split.

---

## 3. Decision

Adopt a **Modular Monolith with Explicit Port/Adapter Boundaries and Event-Driven Broker Evolution**:

- Core synchronous payment orchestration executes inside one Spring Boot 4.2.0 (`PayLinkApplication`) modular deployable using Java interfaces and port adapters (`BillerIntegrationPaymentAdapter`, `BillerCatalogPaymentAdapter`, `PaymentFeeCalculator`, `PaymentReconciliationAdapter`).
- External HTTP I/O (`BillerPaymentPort.pay(...)`) deliberately executes **outside** any `@Transactional` method in `PaymentServiceImpl` so wallet row locks are never held across slow `AquaCo` (`2–4s`) or timed-out `ElectroCo` (`10s`) HTTP requests.
- Downstream side-effect/observability flows (`Notifications` on `PaymentOutcomeEvent` and `Reconciliation` on `ReconciliationCompleted`) decouple via post-commit **RabbitMQ** messaging (`paylink.events` topic exchange) configured in `RabbitMessagingConfig`.

---

## 4. Reasons for Choosing

1. **Direct Fit with Brief §3.4:** Implements the modular monolith baseline and executes the required Phase 2 broker evolution without over-engineering 8 separate microservice deployments.
2. **Financial Safety Without Distributed 2PC:** Pessimistic wallet locking (`LockModeType.PESSIMISTIC_WRITE`) and ledger append operations occur locally in SQL Server ACID transactions inside `WalletLedgerServiceImpl` and `PaymentTransactionService`.
3. **Clean Change Isolation:** Proved during the **ElectroCo v2** change request, where piaster arithmetic, renamed v2 JSON fields, and `X-ElectroCo-Signature` HMAC signing lived solely inside `ElectroCoAdapter` and `MockBillerServer` with zero core `payment` changes.

---

## 5. Consequences and Trade-Offs

- **Positive:** Single `mvn clean test` / `docker compose up --build` lifecycle for developers and CI, deterministic ACID financial invariants, and decoupled async notification/reconciliation consumers.
- **Negative / Technical Debt:**
  - Without ArchUnit rules, future contributors could accidentally import internal repositories across modules if code reviews lapse.
  - Vertical/replica scaling still scales the whole backend container together; extracting `notification` or `Reconciliation` into an independent consumer microservice remains straightforward later because they already consume JSON messages from RabbitMQ (`paylink.events`).
