# PayLink Phase 2 — Design Patterns & Architectural Approaches

## 1. Documentation Scope & Accuracy Statement

This document covers **all five design patterns** and key architectural approaches implemented across PayLink, preserving the detailed baseline documentation for **Accounts & Wallet** and **Notifications** while extending coverage to **Biller Integration**, **Fees & Commissions**, **Payment Processing**, and **Fraud Checks**.

- Every class name, interface, method signature, code snippet, and architectural claim below is verified directly against the current source tree and Git history (`final-updates` + Phase 2 broker evolution).
- Where the codebase departs from textbook GoF structure (e.g., repository-backed scheduled retries instead of formal GoF `Command` objects, or single-implementation ports instead of multi-strategy polymorphism), that distinction is stated explicitly.

---

## 2. Comprehensive Pattern Mapping Table

| Pattern (Category) | Module(s) | Actual Classes & Interfaces | Responsibility | Before (Evidence-Backed) | After | Evidence |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Adapter** (Structural) + **Factory/Resolver** (Creational) | `BillerIntegration`, `payment` | `BillerAdapter`, `AbstractHttpBillerAdapter`, `ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`, `BillerIntegrationService#adapterFor`, `BillerIntegrationPaymentAdapter`, `BillerCatalogPaymentAdapter`, `PaymentFeeCalculator`, `PaymentReconciliationAdapter` | Translates heterogeneous biller protocols (REST/JSON v2 + HMAC + piasters, SOAP/XML, async REST + callback) and module ports behind stable domain interfaces. | ElectroCo v1 used `/api/inquiry` and `/api/payments` with decimal pound strings (`MockBillerServer.java` L86–103) before ElectroCo v2 introduced `/api/v2/*`, `amountPiasters`, and HMAC signatures. | Only `ElectroCoAdapter` (and `MockBillerServer`) changed in `c534deb` for ElectroCo v2; `PaymentServiceImpl` and `BillerCatalog` needed zero protocol changes. | `c534deb`, `ElectroCoAdapter.java`, `BillerIntegrationService.java` |
| **Strategy** (Behavioral) + **Simple Factory** (Creational) | `FeesAndCommissions`, `notification`, `Reconciliation` | `FeeStrategy`, `FixedFeeStrategy`, `PercentageFeeStrategy`, `TieredFeeStrategy`, `FeeStrategyResolver`, `NotificationChannelSender`, `MockSmsNotificationSender`, `MockPushNotificationSender`, `MockEmailNotificationSender`, `SettlementParser`, `CsvSettlementParser` | Encapsulates interchangeable fee calculation algorithms and notification delivery channels selected at runtime by rule/configuration. | `FeesAndCommissions` started from TDD failing tests (`f54a4fb`) resolving hardcoded fee rules; `notification` had no channel implementations (`.gitkeep` baseline). | `FeeStrategyResolver` instantiates `FixedFeeStrategy`, `PercentageFeeStrategy`, or `TieredFeeStrategy` dynamically from `FeeRule`; `NotificationServiceImpl` selects `NotificationChannelSender` via `EnumMap`. | `f54a4fb`, `938135f`, `e9bbb76`, `FeeStrategyResolver.java`, `NotificationServiceImpl.java` |
| **State** (Behavioral) + **Factory** (Creational) | `payment` | `PaymentState`, `PaymentStateFactory`, `InitiatedState`, `FundsHeldState`, `SentToBillerState`, `CompletedState`, `FailedState`, `RejectedState`, `UnknownState`, `RefundedState`, `PaymentLifecycleService` | Enforces exact legal payment lifecycle transitions (`§2.5`) and blocks terminal-state tampering (`COMPLETED`, `REJECTED`, `REFUNDED`). | Early Phase 1 AI drafts used unofficial `PENDING` status and permitted `Unknown -> Failed` auto-refunds without transitioning to `Refunded` (`prompt-log.md` L9, L11). | Every transition in `PaymentLifecycleService` checks `stateFactory.getState(current).canTransitionTo(targetState)` and records `PaymentStateTransition` audit rows. | `docs/Prompts/prompt-log.md`, `PaymentLifecycleService.java`, `PaymentStateFactory.java` |
| **Chain of Responsibility** (Behavioral) | `fraud` | `FraudCheckHandler`, `BlockedAccountHandler`, `VelocityLimitHandler`, `AmountLimitHandler`, `DailyLimitHandler`, `FraudCheckService` | Evaluates sequential fraud and limit gates (`BLOCKED` → `VELOCITY` → `AMOUNT` → `DAILY`), short-circuiting on first violation. | Early chain order (`Blocked -> Amount -> Daily -> Velocity`) allowed amount/daily rejections to bypass `Q9` velocity attempt tracking. | `FraudCheckService` wires `BlockedAccountHandler -> VelocityLimitHandler -> AmountLimitHandler -> DailyLimitHandler` with config-driven `FraudProperties` and strict provider validation. | `FraudCheckService.java`, `VelocityLimitHandler.java`, commit history `4ee0a2e` |
| **Observer** (Behavioral) *(evolved via Broker)* | `notification`, `payment`, `Reconciliation`, `messaging` | `PaymentOutcomeEvent`, `PaymentOutcomeNotificationListener`, `RabbitPaymentOutcomePublisher`, `RabbitPaymentOutcomeConsumer`, `ReconciliationCompleted`, `ReconciliationEventPublisher`, `SpringReconciliationEventPublisher`, `RabbitReconciliationEventPublisher`, `ReconciliationEventLogger`, `RabbitReconciliationEventConsumer` | Decouples committed financial state changes (`COMPLETED`/`FAILED`/`REFUNDED`) and reconciliation runs from SMS/Push/Email dispatch and event logging. | Both modules started as `.gitkeep` placeholders; ADR-001 rejected synchronous calls in favor of post-commit Spring events (`4ee0a2e`), then `§3.4` broker evolution moved events to RabbitMQ. | Commit triggers `@TransactionalEventListener(AFTER_COMMIT, fallbackExecution=false)` → `RabbitMQ paylink.events` → idempotent consumers (`NotificationServiceImpl` / `ReconciliationEventLogger`). | `ADR-001`, `ADR-003`, `4ee0a2e`, `PaymentTransactionService.java` L365–391 |
| *Alternative to GoF Command:* **Scheduled Persistent Retries** | `BillerIntegration`, `notification`, `payment` | `PendingBillerRetry` + `BillerRetryScheduler`, `Notification` + `NotificationRetryScheduler`, `Payment` + `PaymentRetryScheduler` | Executes timed retries (`1m/5m/15m` for `UNKNOWN` payments; `1 + 3` attempts for `FAILED` notifications) across restarts. | *(No prior Command class hierarchy existed in Git history.)* | Spring `@Scheduled` pollers query JPA repositories for due records rather than serializing GoF `Command` objects. *(Explicit deviation from Brief §3.4 suggestion.)* | `BillerRetryScheduler.java`, `NotificationRetryScheduler.java`, `PaymentRetryScheduler.java` |
| *Architectural Pattern (Non-GoF):* **Append-Only Ledger** | `AccountsAndWallet` | `Wallet`, `LedgerEntry`, `LedgerEntryType`, `LedgerEntryRepository`, `LedgerBalanceCalculator`, `WalletLedgerServiceImpl`, `PaymentWalletServiceImpl` | Derives `available`, `held`, and `total` balances from immutable ledger entries under `PESSIMISTIC_WRITE` wallet locks instead of mutable balance columns. | Phase 1 design (`ERD.mmd`, `Q1`) explicitly rejected mutable balance columns and double-entry duplication in favor of single typed ledger entries. | `Wallet` stores zero balance columns; `LedgerEntry` blocks ORM updates (`@Immutable`, `updatable=false`, `@PreUpdate`/`@PreRemove`) and isolates per-payment holds/refunds. | `e5ff066`, `4ee0a2e`, `LedgerBalanceCalculator.java`, `WalletLedgerServiceImpl.java` |

---

## 3. Detailed Analysis of the Five Design Patterns

### Pattern 1: Adapter (Structural) & Factory / Registry (Creational)

- **Pattern Name & Category:** **Adapter** (GoF Structural) paired with a Spring **Factory / Strategy Lookup** (`BillerIntegrationService#adapterFor`).
- **Problem Solved in PayLink:** PayLink integrates utility billers with incompatible protocols and data models: **ElectroCo v2** (REST/JSON, integer piasters, HMAC-SHA256 `X-ElectroCo-Signature`), **AquaCo** (SOAP/XML over HTTP, 2–4s latency), and **TopUpNet** (asynchronous REST JSON returning `202 Accepted` followed by a callback webhook). Core `PaymentServiceImpl` cannot afford biller-specific formatting, XML parsing, or signature math (`NFR-4`).
- **Why Selected:** Allows onboarding or upgrading a biller strictly inside `com.example.paylink.BillerIntegration` (proven by the Phase 2 ElectroCo v2 change request).
- **Actual Classes Involved:**
  - Target interface: `src/main/java/com/example/paylink/BillerIntegration/adapter/BillerAdapter.java`
  - Shared HTTP helper: `AbstractHttpBillerAdapter.java`
  - Adapters: `ElectroCoAdapter.java`, `AquaCoAdapter.java`, `TopUpNetAdapter.java`
  - Dispatcher/Registry: `BillerIntegrationService.java`
  - Hexagonal port adapters in `payment`: `BillerIntegrationPaymentAdapter` (`BillerPaymentPort`), `BillerCatalogPaymentAdapter` (`PaymentCatalogPort`), `PaymentFeeCalculator` (`PaymentFeePort`).
- **How It Works & Class Collaboration:** `BillerIntegrationService` receives `List<BillerAdapter>` via Spring constructor injection. When `submitPayment(...)` or `inquire(...)` runs, `adapterFor(biller.name())` finds the matching adapter via `adapter.supports(billerName)` and invokes `pay(...)`, `inquire(...)`, or `queryPayment(...)`, returning normalized `AdapterInquiryResult` / `AdapterPaymentResult`.
- **Actual Project Code Example (`ElectroCoAdapter.java` lines 78–94):**
```java
@Override
public AdapterPaymentResult pay(BillerPaymentRequest request, String callbackUrl) {
    try {
        long amountPiasters = toPiasters(request.amount());
        String meter = request.inputFields() == null
                ? ""
                : request.inputFields().getOrDefault("meterNumber", "");
        String body = mapper.writeValueAsString(Map.of(
                "txReference", request.paymentReference(),
                "amountPiasters", amountPiasters,
                "meterNo", meter,
                "attributes", request.inputFields() == null ? Map.of() : request.inputFields()));
        return mapV2PaymentResult(json(sendSigned("/api/v2/payments", "POST", "application/json", body)));
    } catch (tools.jackson.core.JacksonException ex) {
        throw new BillerIntegrationException("Could not create ElectroCo v2 payment request", ex);
    }
}
```
- **Benefits & Limitations:** Absorbed ElectroCo v2 (piasters, `meterNo`, `txReference`, `X-ElectroCo-Signature`) with zero edits to `PaymentServiceImpl`. **Limitation:** Adding a non-HTTP biller (e.g., batch CSV `NetCo`) fits `BillerAdapter` awkwardly because `BillerIntegrationService.inquire/submitPayment` assumes per-payment synchronous/async HTTP flow rather than daily batch aggregation.
- **Compliance Assessment:** Follows Object Adapter cleanly; `adapterFor(...)` acts as a polymorphic Spring registry/factory.

---

### Pattern 2: Strategy (Behavioral)

- **Pattern Name & Category:** **Strategy** (GoF Behavioral).
- **Problem Solved in PayLink:** Fee calculation varies by biller category (`2.50 EGP` fixed for electricity/water, `1.5%` min `1.00 EGP` for mobile top-up, `2.00`/`4.00 EGP` tiered for internet per Brief §2.6), while notification dispatch varies by channel (`SMS`, `PUSH`, `EMAIL`). Hardcoding `if/else` math inside payment or notification orchestration violates Open/Closed and complicates `FR-24` live configuration.
- **Why Selected:** Each rule/channel becomes independently unit-testable with plain JUnit assertions (`FeeStrategy` tests take milliseconds with zero Spring context) and configurable at runtime.
- **Actual Classes Involved:**
  - **Fees (`FeesAndCommissions`):** `FeeStrategy.java`, `FixedFeeStrategy.java`, `PercentageFeeStrategy.java`, `TieredFeeStrategy.java`, `FeeStrategyResolver.java`, `FeeCalculator.java`, `FeeService.java`.
  - **Notifications (`notification.channel`):** `NotificationChannelSender.java`, `AbstractMockNotificationSender.java`, `MockSmsNotificationSender.java`, `MockPushNotificationSender.java`, `MockEmailNotificationSender.java`.
- **How It Works & Collaboration:**
  - `FeeStrategyResolver#resolve(FeeRule)` constructs the appropriate `FeeStrategy` (`FIXED`, `PERCENTAGE`, or `TIERED`) from runtime `FeeRule` metadata (loaded by `AdminConfigService` / `PropertiesFeeRuleProvider`), and `FeeCalculator` executes `strategy.calculate(amount)` before applying promotions and commission splits.
  - `NotificationServiceImpl` indexes all injected `NotificationChannelSender` beans into an `EnumMap<NotificationChannel, NotificationChannelSender>` and selects the matching strategy dynamically for each enabled channel (`SMS`, `PUSH`, optional `EMAIL`).
- **Actual Project Code Example (`PercentageFeeStrategy.java` lines 16–26):**
```java
@Override
public BigDecimal calculate(BigDecimal amount) {
    if (amount == null || amount.signum() < 0) {
        throw new IllegalArgumentException("amount must not be null or negative");
    }
    BigDecimal rounded = amount.multiply(percentageRate).setScale(2, RoundingMode.HALF_UP);
    if (rounded.compareTo(minimumFee) < 0) {
        return minimumFee.setScale(2, RoundingMode.HALF_UP);
    }
    return rounded;
}
```
- **Benefits & Limitations:** Clean mathematical isolation (`HALF_UP` vs `HALF_EVEN` commission rounding) and channel replacement. **Deviation/Weakness:** `FixedFeeStrategy`, `PercentageFeeStrategy`, and `TieredFeeStrategy` duplicate the `amount == null || amount.signum() < 0` guard (`prompt-log.md` row 16). In `notification`, `NotificationTemplateRenderer` (`DefaultNotificationTemplateRenderer`) and `NotificationRecipientResolver` (`MockNotificationRecipientResolver`) currently have single implementations, so they act as service ports rather than multi-implementation Strategies.
- **Compliance Assessment:** **Strong GoF compliance** in both `FeeStrategy` and `NotificationChannelSender`.

---

### Pattern 3: State (Behavioral) & State Factory (Creational)

- **Pattern Name & Category:** **State** (GoF Behavioral) combined with `PaymentStateFactory`.
- **Problem Solved in PayLink:** Brief §2.5 defines a strict 8-state payment machine (`INITIATED`, `FUNDS_HELD`, `SENT_TO_BILLER`, `COMPLETED`, `FAILED`, `REJECTED`, `UNKNOWN`, `REFUNDED`). Allowing illegal jumps—such as auto-refunding an `UNKNOWN` payment before reconciliation confirms it, or charging an already `COMPLETED` payment twice—causes financial loss.
- **Why Selected:** Isolating transition rules per state prevents bloated `switch` statements in `PaymentTransactionService` and guarantees that terminal states (`COMPLETED`, `REJECTED`, `REFUNDED`) forbid automated transitions.
- **Actual Classes Involved:**
  - `PaymentState.java` (state contract: `boolean canTransitionTo(PaymentStatus targetState)`)
  - `PaymentStateFactory.java`
  - Concrete states: `InitiatedState.java`, `FundsHeldState.java`, `SentToBillerState.java`, `CompletedState.java`, `FailedState.java`, `RejectedState.java`, `UnknownState.java`, `RefundedState.java`
  - Context / Enforcer: `PaymentLifecycleService.java` + `Payment.java`
- **How It Works & Collaboration:** Before persisting any automated transition, `PaymentLifecycleService.transitionPayment(...)` calls `stateFactory.getState(current).canTransitionTo(targetState)` and throws `InvalidPaymentTransitionException` on illegal transitions, otherwise updating `Payment` and appending an immutable `PaymentStateTransition` row.
- **Actual Project Code Example (`SentToBillerState.java` & `PaymentLifecycleService.java`):**
```java
// SentToBillerState.java
public final class SentToBillerState implements PaymentState {
    @Override
    public boolean canTransitionTo(PaymentStatus targetState) {
        return targetState == PaymentStatus.COMPLETED
                || targetState == PaymentStatus.FAILED
                || targetState == PaymentStatus.UNKNOWN;
    }
}
```
```java
// PaymentLifecycleService.java L33-37
PaymentStatus current = payment.getState();
if (!stateFactory.getState(current).canTransitionTo(targetState)) {
    throw new InvalidPaymentTransitionException("Transition not allowed: " + current + " -> " + targetState);
}
payment.transitionTo(targetState);
```
- **Benefits & Limitations:** Enforces Brief §2.5 deterministically (verified by `PaymentStateMachineTest`). **Deviation/Limitation:** PayLink's `PaymentState` implementations act as **transition validators** (`canTransitionTo`) rather than behavioral state objects executing side effects (`onConfirm`, `onTimeout`), which remain orchestrated in `PaymentTransactionService`. Additionally, optional `FR-27` Support refund (`COMPLETED -> REFUNDED`) uses a separate explicit method `PaymentLifecycleService#applySupportRefundTransition` rather than opening `CompletedState` to automated transitions—an intentional safety trade-off.
- **Compliance Assessment:** Pragmatic **State-Validation variant** of the GoF State pattern; `FR-27` support bypass is documented and localized.

---

### Pattern 4: Chain of Responsibility (Behavioral)

- **Pattern Name & Category:** **Chain of Responsibility** (GoF Behavioral).
- **Problem Solved in PayLink:** Every payment must pass multiple risk gates before holding wallet funds: permanent/manual account blocks, velocity throttling (`>5` attempts in `60s` → `10m` block per `FR-19`/`Q9`), single-payment EGP bounds (`5.00–10,000.00 EGP`), and tier daily limits (`5,000.00` Basic / `30,000.00` Verified).
- **Why Selected:** Decouples each fraud rule into an independent unit with configurable properties (`FraudProperties`) and fail-fast short-circuiting so a blocked account triggers zero unnecessary daily-sum DB queries.
- **Actual Classes Involved:**
  - Handler interface: `src/main/java/com/example/paylink/fraud/chain/FraudCheckHandler.java`
  - Handlers: `BlockedAccountHandler.java`, `VelocityLimitHandler.java`, `AmountLimitHandler.java`, `DailyLimitHandler.java`
  - Assembler/Service: `FraudCheckService.java`, `FraudValidation.java`, `FraudModuleConfig.java`, `FraudProperties.java`
- **How It Works & Collaboration:** `FraudCheckService` links the chain in strict order: `BlockedAccountHandler -> VelocityLimitHandler -> AmountLimitHandler -> DailyLimitHandler -> null`. Each handler validates inputs via `FraudValidation`, evaluates its provider or bounds, returns `FraudCheckResult(false, reason)` immediately on violation, or delegates to `next.check(request)`.
- **Actual Project Code Example (`FraudCheckService.java` L43–57):**
```java
blockedAccountHandler.setNext(velocityLimitHandler);
velocityLimitHandler.setNext(amountLimitHandler);
amountLimitHandler.setNext(dailyLimitHandler);
dailyLimitHandler.setNext(null);

this.firstHandler = blockedAccountHandler;
```
- **Benefits & Limitations:** Enforces `Q9` velocity tracking before amount/daily rejection short-circuits and prevents double counting (`paymentCount + 1`). **Weakness:** Notice `AmountLimitHandler` still falls after `VelocityLimitHandler` by design for `Q9`, meaning an invalid amount attempt counts against velocity (intentional per `Q9` "all initiated payment requests... including failed or rejected attempts"), while chain order is fixed inside `FraudCheckService`'s constructor rather than dynamically ordered via `@Order`.
- **Compliance Assessment:** **Classic textbook Chain of Responsibility** implementation.

---

### Pattern 5: Observer (Behavioral) & Scheduled Retry Alternative to Command

- **Pattern Name & Category:** **Observer** (GoF Behavioral), evolved from Spring Application Events (`ADR-001`) to RabbitMQ AMQP messaging (`ADR-003`). *(Plus an honest assessment of Brief §3.4's suggested `Command (retries)`.)*
- **Problem Solved in PayLink:** Payment completion/failure must notify customers (`FR-22`, SMS + Push) and reconciliation completion must emit `ReconciliationCompleted`, without coupling `PaymentTransactionService` or `ReconciliationService` to external provider latency or failures (`Hard Case #5`).
- **Actual Classes Involved:**
  - **Notifications:** `PaymentOutcomeEvent`, `PaymentOutcomeNotificationListener` (in-process `@TransactionalEventListener(AFTER_COMMIT)` mode when broker disabled), `RabbitPaymentOutcomePublisher` (`@TransactionalEventListener(AFTER_COMMIT)` → RabbitMQ `paylink.events`), `RabbitPaymentOutcomeConsumer` (`@RabbitListener`), `NotificationServiceImpl`.
  - **Reconciliation:** `ReconciliationCompleted`, `ReconciliationEventPublisher`, `SpringReconciliationEventPublisher` (in-process), `RabbitReconciliationEventPublisher` (RabbitMQ after-commit), `ReconciliationEventLogger` (`@EventListener`), `RabbitReconciliationEventConsumer` (`@RabbitListener`).
  - **Broker Topology:** `MessagingProperties`, `RabbitMessagingConfig` (durable `TopicExchange`, `DirectExchange` DLX, `.dlq` dead-letter queues, `JacksonJsonMessageConverter`).
- **Actual Project Code Example (`RabbitPaymentOutcomePublisher.java` & `PaymentTransactionService.java`):**
```java
@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
public void publishAfterCommit(PaymentOutcomeEvent event) {
    if (event == null) {
        return;
    }
    try {
        rabbitTemplate.convertAndSend(
                properties.getExchange(),
                properties.getNotificationsRoutingKey(),
                event,
                message -> {
                    message.getMessageProperties().setMessageId(event.eventId());
                    message.getMessageProperties().setCorrelationId(event.paymentReference());
                    return message;
                });
    } catch (RuntimeException ex) {
        log.error("Failed to publish PaymentOutcomeEvent to RabbitMQ for paymentId={}",
                event.paymentId(), ex);
    }
}
```
- **Benefits & Limitations:** Strict `AFTER_COMMIT` (`fallbackExecution = false`) guarantees rolled-back payments never notify customers; RabbitMQ queues isolate broker consumers and preserve failed deliveries via retries + DLQs. **Limitation:** Still retains a sub-millisecond JVM crash window between DB commit and `rabbitTemplate.convertAndSend` until a Transactional Outbox table is added.
- **Note on Brief §3.4 "Command (retries)" Suggestion:** PayLink does **not** use a GoF `Command` interface with `execute()`/`undo()` wrappers. Instead, retries are modeled cleanly as **durable JPA state entities polled by `@Scheduled` workers** (`PendingBillerRetry` + `BillerRetryScheduler`, `Notification` + `NotificationRetryScheduler`, `Payment` + `PaymentRetryScheduler`), which survive JVM restarts better than in-memory `Command` objects.

---

## 4. Accounts & Wallet — Append-Only Ledger Architecture (Non-GoF)

As documented in [ADR-004](adr/ADR-004-data-ownership-and-financial-ledger.md), `AccountsAndWallet` implements an **Append-Only Ledger Architecture** (not GoF Facade and not full Event Sourcing):
- `Wallet.java` holds no `balance` columns (`validateSingleOwner()` enforces single-owner invariants with `uk_wallets_owner`).
- `LedgerEntry.java` enforces ORM/application immutability (`@Immutable`, `updatable = false`, `@PreUpdate`/`@PreRemove` throwing `ImmutableLedgerException`, and minimal Spring Data `Repository` omitting delete methods), noting that DB-level `DENY UPDATE/DELETE` triggers are a future hardening item.
- `LedgerBalanceCalculator.java` computes exact 2-decimal `HALF_EVEN` balances:
  - `available = TOP_UP + HOLD_RELEASE + REFUND + FEE_CREDIT + COMMISSION_CREDIT - HOLD - COMMISSION_CLAWBACK - FEE_REVERSAL`
  - `held = HOLD - FINAL_CHARGE - HOLD_RELEASE`
  - `total = available + held`
  - Per-payment guards (`calculateHeldBalanceForPayment`, `calculateRemainingRefundableForPayment`) prevent cross-payment hold release or excessive refunds under `LockModeType.PESSIMISTIC_WRITE` (`WalletLedgerServiceImpl`).
- `PaymentWalletServiceImpl` acts as a payment-scoped service boundary (enforcing `FAILED` before hold release and `COMPLETED` before refund).

---

## 5. Critical Review of AI-Generated Suggestions (Rejected or Modified)

Every case below is grounded in `docs/Prompts/prompt-log.md`, existing ADRs, or code/audit history in this repository:

| # | Context / Source | What the AI Suggested | What Was Decided Instead | Why Rejected or Modified (Technical Reasoning) |
| :--- | :--- | :--- | :--- | :--- |
| **1** | **Phase 1 Requirements** (`prompt-log.md` row 5, `2026-11-24`) | Generalized nightly settlement CSV reconciliation to *all* utility billers, grouped Student Team & TAs under System Stakeholders, and flattened optional Admin/Support features (`Should`/`Could`) to mandatory (`Must`). | Separated `2.1 Project Stakeholders`, restricted settlement files per actual biller behavior (ElectroCo nightly CSV vs AquaCo sync / TopUpNet async callback), and preserved MoSCoW priorities. | Prevented contradictory requirements between FR-15 integration protocols and FR-26 reconciliation and protected grading scope accuracy. |
| **2** | **Payment Lifecycle States** (`prompt-log.md` row 9 & 11, `2026-11-24`) | Introduced an unofficial `PENDING` status name and allowed `Unknown -> Failed` transitions to release held money directly without transitioning to `Refunded`; also credited agent commissions to a generic mutable balance. | Enforced exact Brief §2.5 state enum (`INITIATED`, `FUNDS_HELD`, `SENT_TO_BILLER`, `COMPLETED`, `FAILED`, `REJECTED`, `UNKNOWN`, `REFUNDED`), requiring `FAILED -> REFUNDED`, and credited agent commissions strictly as `COMMISSION_CREDIT` ledger entries. | Directly violated Brief §2.5 ("no other transitions") and `FR-5` ledger-only balance computation (`PaymentStateFactory`, `WalletLedgerServiceImpl`). |
| **3** | **Fee Rounding TDD Boundary Tests** (`prompt-log.md` row 15, `2026-12-13`) | AI generated `1001.00 -> 15.02` as a test distinguishing `RoundingMode.HALF_UP` from `HALF_EVEN`, plus misnamed a `1000.30` rounding test (`15.0045` rounds down in both modes). | Replaced/supplemented test vector with `1003.00 -> 15.05` (where `15.045` rounds to `15.05` under `HALF_UP` vs `15.04` under `HALF_EVEN`). | Mathematical verification showed AI's original test data would still pass even if the wrong rounding mode (`HALF_EVEN`) had been implemented on percentage fees. |
| **4** | **Fraud Chain Ordering** (`FraudCheckService.java`, Stage 2 Fraud Refactor) | Initial chain placed `BlockedAccountHandler -> AmountLimitHandler -> DailyLimitHandler -> VelocityLimitHandler` (evaluating amount & daily limits before velocity). | Reordered in `FraudCheckService` to `Blocked -> Velocity -> Amount -> Daily`, adding `paymentCount + 1` contract and clock-driven temporary block expiration (`AccountBlockSupport`). | Per `Q9`, **all** initiated payment attempts (including rejected attempts) must count toward the `>5 in 60s` rule; putting amount/daily checks first allowed rapid-fire invalid requests to bypass velocity throttling. |
| **5** | **Notification Event Listener Transaction Safety & Retry Count** (`prompt-log.md` row 24, `PaymentOutcomeNotificationListener.java`, `NotificationIntegrationTest.java`) | Early implementation included `fallbackExecution = true` on `@TransactionalEventListener(AFTER_COMMIT)` and risked treating 3 total attempts (initial + 2 retries) as the limit. | Explicitly set `fallbackExecution = false` on both `PaymentOutcomeNotificationListener` and `RabbitPaymentOutcomePublisher`, and enforced `1 initial attempt + 3 retries = 4 max attempts` before `UNDELIVERED`. | `fallbackExecution = true` would execute notifications outside a transaction or risk masking rolled-back payments; `FR-23` explicitly mandates **3 retries** *after* a failed delivery. |
| **6** | **Over-Classification of GoF Patterns & Event Sourcing** (`design-patterns-accounts-wallet-notifications.md` review) | Initial pattern documentation labeled `AccountsAndWallet` as Event Sourcing, `PaymentWalletService` as GoF Facade, and `NotificationTemplateRenderer`/`NotificationRecipientResolver` as GoF Strategy, and claimed absolute DB immutability. | Reclassified `AccountsAndWallet` accurately as **Append-Only Ledger Architecture** (stateful entities + derived balances), clarified ORM-only immutability vs SQL triggers, and labeled single-implementation interfaces as service ports rather than GoF Strategies. | Preserved architectural honesty under senior code/TA review; claiming patterns without multiple interchangeable strategies or event replay violates GoF definitions and risks losing points during the individual lab discussion. |
| **7** | **Spring Boot 4 Jackson / AMQP Starter Assumptions** *(Phase 2 Broker Implementation)* | Generic Spring Boot tutorials/AI defaults assume `spring-boot-starter-amqp` provides `RabbitTemplate`/`@RabbitListener` and `Jackson2JsonMessageConverter` (`com.fasterxml.jackson`). | Used Spring Boot 4.2.0's `spring-boot-starter-rabbitmq` and Jackson 3 `JacksonJsonMessageConverter` (`tools.jackson`) with explicit package allowlisting (`RabbitMessagingConfig.java`). | In Spring Boot 4.2.0 / Spring AMQP 4.2.0, `spring-boot-starter-amqp` only includes AMQP 1.0 client dependencies; only inspection of `spring-boot-dependencies-4.2.0.pom` and `javap` prevented broken imports and insecure default deserialization. |
