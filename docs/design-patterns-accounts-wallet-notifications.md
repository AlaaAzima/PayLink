# Design Patterns & Architectural Approaches: Accounts & Wallet and Notifications

## 1. Introduction and Documentation Scope

This document describes the architectural approach and design patterns genuinely implemented in the two PayLink backend modules assigned to the author:

1. **Accounts & Wallet** (`com.example.paylink.AccountsAndWallet`)
2. **Notifications** (`com.example.paylink.notification`)

### Scope & Accuracy Statement
- Only source code and configuration belonging to **Accounts & Wallet** and **Notifications** were inspected and documented here; other modules are intentionally excluded.
- Every pattern, class name, method, field, database constraint, and execution flow in this document corresponds strictly to existing files in the repository.
- Cross-module integration points that depend on modules not yet implemented (specifically **Payment Processing** calling `PaymentWalletService` or publishing live payment events) are explicitly marked as **pending**.

---

## 2. Accounts & Wallet – Append-Only Ledger Architecture

### Architectural Classification (Distinct from GoF Patterns)
Accounts & Wallet implements an **Append-Only Ledger Architecture** (Ledger-Based Architecture). **This is an architectural and financial domain-modeling approach—not a formal Gang of Four (GoF) design pattern, and not full Event Sourcing.**

- Unlike full Event Sourcing, `Customer`, `Agent`, and `Wallet` are standard state-based JPA entities persisted in relational tables rather than aggregates reconstructed by replaying a full domain event stream with event snapshots/versioning.
- Instead, **wallet balances** are never stored as mutable columns on `Wallet`; every monetary movement appends an immutable `LedgerEntry` row, and `available`, `held`, and `total` balances are computed dynamically by summing those entries by `LedgerEntryType`.

Within this module boundary, [PaymentWalletService](../src/main/java/com/example/paylink/AccountsAndWallet/service/PaymentWalletService.java) and [PaymentWalletServiceImpl](../src/main/java/com/example/paylink/AccountsAndWallet/service/PaymentWalletServiceImpl.java) act as a **payment-oriented service/module boundary** (contract over `WalletLedgerService` enforcing payment-status preconditions such as refusing hold release when a payment is not `FAILED` and refusing completed-payment refunds when a payment is not `COMPLETED`), rather than a multi-subsystem GoF Facade.

### Core Mechanisms Observed in Code

#### A. No Mutable Balance Fields on `Wallet`
- [Wallet.java](../src/main/java/com/example/paylink/AccountsAndWallet/model/Wallet.java) stores only `walletId`, `ownerType` (`CUSTOMER`, `AGENT`, `PLATFORM`), `ownerId`, bidirectional `customer`/`agent` links, `currency`, `createdAt`, and optimistic `@Version`.
- There are **no** `availableBalance`, `heldBalance`, or `totalBalance` database columns or setters on `Wallet`, so application code cannot directly overwrite a wallet balance field.
- `@PrePersist` and `@PreUpdate` hook `validateSingleOwner()` enforces consistency among `ownerType`, `ownerId`, `customer`, and `agent`, reinforced by unique constraint `uk_wallets_owner` on `(owner_type, owner_id)`.

#### B. Application-Level `LedgerEntry` Immutability vs Database Enforcement
`LedgerEntry` immutability is enforced at the **application and ORM (Hibernate/JPA) layers** through four mechanisms:
1. **Hibernate & Column Metadata:** [LedgerEntry.java](../src/main/java/com/example/paylink/AccountsAndWallet/model/LedgerEntry.java) is annotated with `@Immutable`, sets `updatable = false` on all 10 persisted columns (`entry_id`, `wallet_id`, `entry_type`, `amount`, `currency`, `payment_id`, `payment_reference`, `event_reference`, `description`, `occurred_at`), and exposes only getters plus factory method `LedgerEntry.create(...)` (private constructor).
2. **JPA Lifecycle Callbacks:** `@PreUpdate` (`preventUpdate()`) and `@PreRemove` (`preventDelete()`) throw `ImmutableLedgerException` if a JPA entity update or removal is attempted through the ORM.
3. **Restricted Repository Contract:** [LedgerEntryRepository.java](../src/main/java/com/example/paylink/AccountsAndWallet/repository/LedgerEntryRepository.java) extends Spring Data's minimal `org.springframework.data.repository.Repository<LedgerEntry, String>` rather than `JpaRepository` or `CrudRepository`, omitting `delete`, `deleteById`, and `deleteAll` methods while exposing `save`, `saveAndFlush`, and read/aggregation queries.

> **Important Distinction:** These protections operate at the **Java application, Spring Data repository, and JPA/Hibernate ORM layers**. They prevent accidental updates or deletions through JPA entities and repository APIs, **but they do not enforce database-level immutability**—no SQL `TRIGGER`, `DENY UPDATE`/`DENY DELETE` database permissions, or read-only table permissions are configured in the current schema to block raw SQL statements executed outside JPA.

#### C. Balance Derivation Formula
[LedgerBalanceCalculator.java](../src/main/java/com/example/paylink/AccountsAndWallet/service/LedgerBalanceCalculator.java) derives exact EGP balances using `BigDecimal` (`RoundingMode.HALF_EVEN`, scale `2`) from aggregated `SUM(e.amount) ... GROUP BY e.entryType` queries:

- **Available Balance:**
  $$\text{available} = \text{TOP\_UP} + \text{HOLD\_RELEASE} + \text{REFUND} + \text{FEE\_CREDIT} + \text{COMMISSION\_CREDIT} - \text{HOLD} - \text{COMMISSION\_CLAWBACK} - \text{FEE\_REVERSAL}$$
- **Held Balance:**
  $$\text{held} = \text{HOLD} - \text{FINAL\_CHARGE} - \text{HOLD\_RELEASE}$$
- **Total Balance:**
  $$\text{total} = \text{available} + \text{held}$$
- **Payment-Scoped Guards:**
  - `calculateHeldBalanceForPayment(...)` computes `HOLD - FINAL_CHARGE - HOLD_RELEASE` for a specific `(walletId, paymentReference)` so one payment cannot finalize or release funds held for a different payment.
  - `calculateRemainingRefundableForPayment(...)` computes `FINAL_CHARGE - REFUND` for a specific `(walletId, paymentReference)` so completed-payment refunds (`FR-27`) cannot exceed settled charges.

#### D. Transactional Recording, Locking, and Idempotency
In [WalletLedgerServiceImpl.java](../src/main/java/com/example/paylink/AccountsAndWallet/service/WalletLedgerServiceImpl.java):
- All ledger writes acquire a pessimistic database write lock on the target wallet row via `WalletRepository.findByIdForUpdate(walletId)` or `findByOwnerForUpdate(...)` (`LockModeType.PESSIMISTIC_WRITE`) inside `@Transactional`.
- Every entry enforces positive monetary amount normalized to 2 decimal places (`RoundingMode.HALF_EVEN`), currency equality against `wallet.getCurrency()`, non-blank `eventReference` (database unique column), and non-blank `paymentReference` for payment movements (`HOLD`, `FINAL_CHARGE`, `HOLD_RELEASE`, `REFUND`).
- Owner-type compatibility prevents misposting (e.g., `FEE_CREDIT`/`FEE_REVERSAL` only on `PLATFORM`, `COMMISSION_CREDIT`/`COMMISSION_CLAWBACK` only on `AGENT`, and `TOP_UP`/`HOLD`/`HOLD_RELEASE`/`FINAL_CHARGE`/`REFUND` forbidden on `PLATFORM`).
- Idempotency (`verifyIdempotentReplay`): if `eventReference` already exists (or hits a `DataIntegrityViolationException`), identical `(walletId, entryType, amount, paymentReference)` replays return the original `LedgerEntryResponse`, while conflicting parameters raise `DuplicateLedgerEntryException`.

---

## 3. Notifications – Observer Pattern

### GoF Design Pattern Classification
The Notifications module implements the **Observer** behavioral design pattern (GoF) using Spring's application event mechanism (`@TransactionalEventListener` combined with `@Async`).

In addition, to decouple orchestration from channel providers, the module uses:
- **Strategy Pattern (GoF)** via [NotificationChannelSender.java](../src/main/java/com/example/paylink/notification/channel/NotificationChannelSender.java): `NotificationServiceImpl` collects all `NotificationChannelSender` beans into an `EnumMap<NotificationChannel, NotificationChannelSender>` and selects the matching channel sender at runtime (`SMS`, `PUSH`, `EMAIL`), backed by three concrete mock implementations selectable/replaceable via `paylink.notifications.providers.mode`.
- **Service Abstractions / Ports (Single-Implementation Interfaces):**
  - [NotificationTemplateRenderer.java](../src/main/java/com/example/paylink/notification/template/NotificationTemplateRenderer.java) currently has a single implementation ([DefaultNotificationTemplateRenderer.java](../src/main/java/com/example/paylink/notification/template/DefaultNotificationTemplateRenderer.java))—it is a clean formatting abstraction rather than an active multi-strategy selection mechanism.
  - [NotificationRecipientResolver.java](../src/main/java/com/example/paylink/notification/channel/NotificationRecipientResolver.java) currently has a single implementation ([MockNotificationRecipientResolver.java](../src/main/java/com/example/paylink/notification/channel/MockNotificationRecipientResolver.java))—it serves as a recipient-lookup port/adapter rather than a GoF Strategy.

### Observer Implementation Components
1. **Event Contract (Subject Payload):** [PaymentOutcomeEvent.java](../src/main/java/com/example/paylink/notification/event/PaymentOutcomeEvent.java)
   - Immutable Java `record` holding `eventId`, `paymentId`, `paymentReference`, `customerId`, `billerName`, `totalAmount`, `currency`, `outcome` ([NotificationOutcomeType.java](../src/main/java/com/example/paylink/notification/model/NotificationOutcomeType.java): `PAYMENT_COMPLETED` or `PAYMENT_FAILED`), `failureReason`, and `occurredAt`.
   - Compact constructor rejects blank identifiers/currency/billerName or null amounts/outcome/timestamps.
   - `UNKNOWN` outcomes have no constant in `NotificationOutcomeType` because notifications must not be sent while payment status is `Unknown` (`Q6`).
2. **Observer Listener (Implemented):** [PaymentOutcomeNotificationListener.java](../src/main/java/com/example/paylink/notification/listener/PaymentOutcomeNotificationListener.java)
   - Annotated with `@Async("notificationTaskExecutor")` and `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)`.
   - `phase = TransactionPhase.AFTER_COMMIT` and `fallbackExecution = false` guarantee that `onPaymentOutcome(PaymentOutcomeEvent)` runs **only** when published inside an active transaction that commits successfully; rolled-back or non-transactional publications do not trigger notifications.
   - Wraps `notificationService.handlePaymentOutcome(event)` in a `try/catch (RuntimeException)` so async failures are logged without crashing callers.
3. **Separation of Concerns:**
   - **Event Listening:** `PaymentOutcomeNotificationListener` handles only Spring transaction phase binding, async executor dispatch, and top-level error containment.
   - **Orchestration & Retry State:** `NotificationServiceImpl` + `NotificationRetryScheduler` manage channel routing, duplicate detection, persistence (`Notification`), retry scheduling (`1 initial attempt + up to 3 retries = 4 max attempts`), and `UNDELIVERED` transition.
   - **Template Rendering:** `DefaultNotificationTemplateRenderer` formats `NotificationMessage` from externalized `NotificationProperties.Templates`.
   - **Channel Delivery:** `MockSmsNotificationSender`, `MockPushNotificationSender`, and `MockEmailNotificationSender` (extending `AbstractMockNotificationSender`) execute simulated local delivery behind `NotificationChannelSender`, replaceable without modifying orchestration or listeners.

### Publisher Integration Status
> **Pending Production Publisher:** The **Payment Processing** module (`com.example.paylink.payment`) currently has no Java implementation. While the Notifications **event contract and Observer listener** are fully implemented, no production payment service publishes `PaymentOutcomeEvent` yet. The Spring `ApplicationEventPublisher` → `@TransactionalEventListener(AFTER_COMMIT)` flow is currently exercised in [NotificationIntegrationTest.java](../src/test/java/com/example/paylink/notification/NotificationIntegrationTest.java) using `TransactionTemplate`.

---

## 4. Class-by-Class Implementation Explanation

### Accounts & Wallet (`com.example.paylink.AccountsAndWallet`)

| Class / Interface | Role | Key Responsibilities |
| :--- | :--- | :--- |
| `Wallet` | Entity (`wallets`) | 1-to-1 owner-scoped container (`CUSTOMER`, `AGENT`, `PLATFORM`) with `uk_wallets_owner`, `@Version`, and `@PrePersist`/`@PreUpdate` owner invariant validation; contains **zero** balance fields. |
| `LedgerEntry` | ORM-Immutable Entity (`ledger_entries`) | `@Immutable` append-only financial event record; all columns `updatable = false`; `@PreUpdate`/`@PreRemove` throw `ImmutableLedgerException`. |
| `LedgerEntryType` | Enum | Defines `TOP_UP`, `HOLD`, `HOLD_RELEASE`, `FINAL_CHARGE`, `REFUND`, `FEE_CREDIT`, `FEE_REVERSAL`, `COMMISSION_CREDIT`, `COMMISSION_CLAWBACK`. |
| `WalletRepository` | JPA Repository | Lookups by owner/wallet plus `@Lock(LockModeType.PESSIMISTIC_WRITE)` queries (`findByIdForUpdate`, `findByOwnerForUpdate`). |
| `LedgerEntryRepository` | Append-Only Repository | Extends minimal `Repository` (omits delete methods); provides `save`, `saveAndFlush`, `findByEventReference`, chronological history queries, and grouped `SUM` projections (`EntryTypeTotal`). |
| `LedgerBalanceCalculator` | Pure Domain Service | Computes `availableBalance`, `heldBalance`, `totalBalance`, remaining payment hold, and remaining payment refundable amount with `BigDecimal` scale 2 (`HALF_EVEN`). |
| `WalletLedgerService` / `WalletLedgerServiceImpl` | Core Ledger Service | Acquires pessimistic wallet lock, checks idempotency (`eventReference`), validates owner/fund invariants, appends `LedgerEntry`, and exposes balance/history queries (with IDOR-safe 404 ownership scoping). |
| `PaymentWalletService` / `PaymentWalletServiceImpl` | Payment Service Boundary | Payment-oriented contract delegating 1-to-1 to `WalletLedgerService` while enforcing `FAILED` status precondition on `releaseHold` and `COMPLETED` status precondition on `refundCompletedPayment`. |
| `WalletTopUpService` / `WalletTopUpServiceImpl` | Top-Up Service | Handles simulated card top-ups (no ledger write when declined) and authorized agent cash deposits via `walletLedgerService.creditTopUp(...)`. |
| `WalletController` | REST Controller | Exposes `/api/wallets/...` balance, ledger history, and card/agent top-up endpoints with caller ownership header checks. |
| `PlatformWalletInitializer` | Startup Runner | Seeds the `PLATFORM` (`PAYLINK_REVENUE`) wallet in configured default currency (`EGP` by default) if absent. |
| `Customer`, `Agent`, `VerificationLevel`, `AccountBlockSupport`, `CustomerAccountServiceImpl`, `AgentAccountServiceImpl`, Controllers & Config | Account Management | Manage customer/agent registration, EGP wallet creation, `BASIC` (`5,000.00` EGP) / `VERIFIED` (`30,000.00` EGP) tiers, and permanent/temporary account blocks. |

### Notifications (`com.example.paylink.notification`)

| Class / Interface | Role | Key Responsibilities |
| :--- | :--- | :--- |
| `PaymentOutcomeEvent` | Observer Event Record | Carries payment outcome details (`PAYMENT_COMPLETED` or `PAYMENT_FAILED`) with fail-fast input validation. |
| `PaymentOutcomeNotificationListener` | Observer Listener | `@Async("notificationTaskExecutor")` + `@TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = false)` delegating safely to `NotificationService`. |
| `Notification` | Entity (`notifications`) | Stores persisted notification record, channel, status (`PENDING`, `SENT`, `FAILED`, `UNDELIVERED`), `deliveryAttempts` (0..4), `retryCount` (0..3), timestamps, sanitized `lastError`, and unique constraint `uk_notification_payment_channel_outcome`. |
| `NotificationChannel`, `NotificationStatus`, `NotificationOutcomeType` | Enums | Define supported channels (`SMS`, `PUSH`, `EMAIL`), lifecycle states, and definitive notification outcomes. |
| `NotificationRepository` | JPA Repository | Deduplication lookup `findByPaymentIdAndChannelAndOutcome`, payment/customer history queries, and due retry lookup `findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc`. |
| `NotificationService` / `NotificationServiceImpl` | Orchestrator | Routes enabled channels (`SMS` + `PUSH` default; `EMAIL` opt-in), prevents duplicate writes, isolates channel failures, executes initial + retry attempts, and queries notification history (`NotificationResponse`). |
| `NotificationRetryScheduler` | Retry Poller | `@Scheduled` component (controlled by `paylink.notifications.retry.scheduler-enabled` and `retry-poll-delay`) triggering `retryFailedNotifications()`. |
| `NotificationTemplateRenderer` / `DefaultNotificationTemplateRenderer` | Template Abstraction | Renders externalized `NotificationProperties.Templates` into `NotificationMessage` with safe fallbacks for missing variables. |
| `NotificationChannelSender` / `AbstractMockNotificationSender` / `MockSmsNotificationSender` / `MockPushNotificationSender` / `MockEmailNotificationSender` | Channel Strategy & Mock Providers | Define `NotificationDispatchCommand` / `NotificationDeliveryResult` strategy contract; active local mock senders under `paylink.notifications.providers.mode=mock` simulate dispatch without real external delivery. |
| `NotificationRecipientResolver` / `MockNotificationRecipientResolver` | Recipient Port | Bridges optional `CustomerAccountService` lookup without assuming `Customer.identifier` is a phone number or email; returns simulated `mock-<channel>:<customerId>` recipients. |
| `NotificationProperties` / `NotificationModuleConfig` | Configuration | Binds and validates `paylink.notifications.*` settings (`max-retries=3`, `retry-delay=30s`, channel toggles, mock metadata, templates) and configures `@EnableAsync`, `@EnableScheduling`, `notificationTaskExecutor`, and `notificationClock`. |

---

## 5. Actual Execution Flows

### Flow 1: Accounts & Wallet – Top-Up, Balance Query, and Payment Operations
1. **Top-Up (`WalletTopUpServiceImpl`):**
   - Validates active customer (and active agent for cash deposits) and checks card decline rules (`simulateDecline` / `"DECLINE"` token before writing any ledger entry).
   - Calls `WalletLedgerServiceImpl.creditTopUp(...)` → acquires `PESSIMISTIC_WRITE` lock on `Wallet` (`findByIdForUpdate`), checks idempotency on `eventReference` (`CARD_TOP_UP:<key>` or `AGENT_TOP_UP:<key>`), appends `LedgerEntry(TOP_UP)`, and returns updated derived balance.
2. **Payment Wallet Operations (`PaymentWalletServiceImpl` – awaiting Payment Processing callers):**
   - **Pre-check:** `hasAvailableFunds(walletId, amount)` calls `getWalletBalance(walletId)` and compares derived `availableBalance >= amount`.
   - **Hold:** `holdFunds(...)` locks wallet (`findByIdForUpdate`), verifies `availableBalance >= amount`, and appends `HOLD` with `paymentReference` (moving value from derived `availableBalance` to `heldBalance`).
   - **Finalize:** `completeHold(...)` locks wallet, verifies total `heldBalance >= amount` **and** per-payment remaining held balance (`HOLD - FINAL_CHARGE - HOLD_RELEASE`) `>= amount`, and appends `FINAL_CHARGE`.
   - **Release Failed Hold:** `releaseHold(...)` enforces `paymentStatus == "FAILED"` (rejecting `UNKNOWN` or other states), locks wallet, verifies per-payment remaining held balance, and appends `HOLD_RELEASE` (restoring `availableBalance`).
   - **Post-Completion Refund (`FR-27`):** `refundCompletedPayment(...)` enforces `paymentStatus == "COMPLETED"`, locks wallet, computes `FINAL_CHARGE - REFUND` for `(walletId, paymentReference)`, rejects amounts above remaining refundable balance, and appends `REFUND`.

### Flow 2: Notifications – Observer Event Dispatch and Retry Progression
1. **Event Trigger (Contract):** Inside an active transaction, a publisher emits `PaymentOutcomeEvent` (`PAYMENT_COMPLETED` or `PAYMENT_FAILED`) via Spring `ApplicationEventPublisher`. *(Pending in Payment Processing; exercised via `TransactionTemplate` in tests.)*
2. **Post-Commit Async Entry:** Upon transaction commit, `PaymentOutcomeNotificationListener.onPaymentOutcome(event)` executes asynchronously on `notificationTaskExecutor`. If the transaction rolls back or no transaction is active (`fallbackExecution = false`), no notification runs.
3. **Per-Channel Dispatch (`NotificationServiceImpl.handlePaymentOutcome`):**
   - Iterates enabled channels (`SMS` and `PUSH` by default; `EMAIL` only when `email-enabled=true`), catching exceptions per channel so one failure does not block another.
   - Checks `findByPaymentIdAndChannelAndOutcome(...)`, renders `NotificationMessage`, resolves recipient, and `saveAndFlush`es `Notification(PENDING)` (catching `DataIntegrityViolationException` if a concurrent duplicate event arrived).
   - Selects the matching `NotificationChannelSender` strategy for `notification.getChannel()` and invokes `send(command)`:
     - Success → `markSent(...)` (`status = SENT`, `deliveryAttempts = 1`, `retryCount = 0`).
     - Failure or `RuntimeException` → `recordFailure(...)` (`status = FAILED`, `deliveryAttempts = 1`, `retryCount = 0`, `nextRetryAt = now + retryDelay`).
4. **Scheduled Retries (`NotificationRetryScheduler` → `retryFailedNotifications`):**
   - Polls `FAILED` rows where `nextRetryAt <= clock.instant()`.
   - `SENT` and `UNDELIVERED` records are never retried.
   - Each failed retry increments `deliveryAttempts` and `retryCount`: retries 1 and 2 remain `FAILED` (`deliveryAttempts = 2, 3`; `retryCount = 1, 2`); if retry 3 fails (`deliveryAttempts = 4`, `retryCount = 3 >= maxRetries`), `Notification` transitions to **`UNDELIVERED`**. Any succeeding retry transitions immediately to **`SENT`**.

---

## 6. Benefits and Reasons for Choosing Each Approach

| Decision | Benefits & Rationale in PayLink |
| :--- | :--- |
| **Append-Only Ledger Architecture (Accounts & Wallet)** | Prevents direct balance overwriting in application code and provides a complete financial audit trail (`TOP_UP`, `HOLD`, `FINAL_CHARGE`, `HOLD_RELEASE`, `REFUND`, `FEE_CREDIT`, `FEE_REVERSAL`, `COMMISSION_CREDIT`, `COMMISSION_CLAWBACK`); allows held vs available funds and per-payment settlement/refund bounds to be verified under pessimistic wallet locking and idempotent `eventReference` keys. |
| **Payment Service Boundary (`PaymentWalletService`)** | Exposes payment-oriented methods (`holdFunds`, `completeHold`, `releaseHold`, `refundCompletedPayment`) and guards payment-status preconditions (`FAILED` / `COMPLETED`) without exposing ledger entry assembly to external callers. |
| **Observer Pattern via `@TransactionalEventListener(AFTER_COMMIT)` + `@Async` (Notifications)** | Decouples Payment Processing from notification channels and gateway latency; ensures rolled-back payments never notify customers; ensures slow or failing SMS/Push providers never roll back committed payments (Hard Case #5); fits PayLink's modular monolith (`ADR-001`) while preserving a clean `PaymentOutcomeEvent` contract for future broker evolution (`§3.4`). |
| **Channel Strategy (`NotificationChannelSender`) & Service Ports** | Lets `NotificationServiceImpl` select channel senders uniformly at runtime and swap mock providers for live SMS/Push/Email adapters without modifying orchestration or listeners. |

---

## 7. Limitations and Pending Integration Points

1. **Pending Payment Processing Integration (`com.example.paylink.payment`):**
   - No `Payment` orchestrator currently invokes `PaymentWalletService` (`holdFunds`, `completeHold`, `releaseHold`, `refundCompletedPayment`) or publishes `PaymentOutcomeEvent` to trigger `PaymentOutcomeNotificationListener`.
2. **Application-Only Ledger Immutability:**
   - `LedgerEntry` immutability is enforced in Java/Hibernate/Spring Data only; database-level triggers or `DENY UPDATE`/`DENY DELETE` permissions are not configured to guard against direct out-of-band SQL statements.
3. **Customer Contact Fields (`AccountsAndWallet`):**
   - `Customer` stores only a generic `identifier` and lacks dedicated phone number, email address, and push device token fields. `MockNotificationRecipientResolver` uses simulated `mock-<channel>:<customerId>` destinations until real customer contact attributes are introduced.
4. **Mock Providers Only:**
   - `MockSmsNotificationSender`, `MockPushNotificationSender`, and `MockEmailNotificationSender` simulate local dispatch and log metadata; they do not transmit real external SMS, push, or email messages.
5. **In-Memory Event Crash Window (`ADR-001`):**
   - Because `PaymentOutcomeEvent` uses in-process Spring events after commit (`AFTER_COMMIT` + `@Async`), an abrupt JVM crash between transaction commit and initial `Notification` persistence is not durably queued until a Transactional Outbox or message broker is added. Persisted `FAILED` notifications do survive restarts and resume via `NotificationRetryScheduler`.
6. **Schema Migrations:**
   - Both modules rely on Hibernate `spring.jpa.hibernate.ddl-auto=update` in runtime configuration; versioned database migrations (Flyway/Liquibase) are not yet configured in the repository.

---

## 8. Source File References

### Accounts & Wallet (`src/main/java/com/example/paylink/AccountsAndWallet/`)
- `model/`: `Wallet.java`, `WalletOwnerType.java`, `LedgerEntry.java`, `LedgerEntryType.java`, `Customer.java`, `Agent.java`, `VerificationLevel.java`, `VerificationTier.java`, `AccountStatus.java`, `AccountBlockSupport.java`
- `repository/`: `WalletRepository.java`, `LedgerEntryRepository.java`, `CustomerRepository.java`, `AgentRepository.java`, `VerificationLevelRepository.java`
- `service/`: `LedgerBalanceCalculator.java`, `WalletLedgerService.java`, `WalletLedgerServiceImpl.java`, `PaymentWalletService.java`, `PaymentWalletServiceImpl.java`, `WalletTopUpService.java`, `WalletTopUpServiceImpl.java`, `CustomerAccountService.java`, `CustomerAccountServiceImpl.java`, `AgentAccountService.java`, `AgentAccountServiceImpl.java`
- `controller/`: `WalletController.java`, `CustomerAccountController.java`, `AgentAccountController.java`
- `config/`: `AccountsModuleConfig.java`, `AccountLimitsProperties.java`, `PlatformWalletInitializer.java`, `VerificationLevelInitializer.java`
- `dto/`: `WalletBalanceResponse.java`, `WalletSummaryResponse.java`, `LedgerEntryResponse.java`, `RecordLedgerEntryRequest.java`, `CardTopUpRequest.java`, `AgentCashTopUpRequest.java`, `TopUpResponse.java`, `RegisterCustomerRequest.java`, `CustomerResponse.java`, `RegisterAgentRequest.java`, `AgentResponse.java`, `ApiErrorResponse.java`
- `exception/`: `AccountsExceptionHandler.java`, `ImmutableLedgerException.java`, `InsufficientBalanceException.java`, `DuplicateLedgerEntryException.java`, `InvalidLedgerOperationException.java`, `CardPaymentDeclinedException.java`, `UnauthorizedWalletAccessException.java`, `AccountNotFoundException.java`, `DuplicateAccountException.java`, `AccountBlockedException.java`, `InvalidVerificationUpgradeException.java`, `VerificationLevelNotFoundException.java`

### Notifications (`src/main/java/com/example/paylink/notification/`)
- `event/`: `PaymentOutcomeEvent.java`
- `listener/`: `PaymentOutcomeNotificationListener.java`
- `model/`: `Notification.java`, `NotificationChannel.java`, `NotificationStatus.java`, `NotificationOutcomeType.java`
- `repository/`: `NotificationRepository.java`
- `service/`: `NotificationService.java`, `NotificationServiceImpl.java`, `NotificationRetryScheduler.java`
- `template/`: `NotificationTemplateRenderer.java`, `DefaultNotificationTemplateRenderer.java`, `NotificationMessage.java`
- `channel/`: `NotificationChannelSender.java`, `AbstractMockNotificationSender.java`, `MockSmsNotificationSender.java`, `MockPushNotificationSender.java`, `MockEmailNotificationSender.java`, `NotificationRecipientResolver.java`, `MockNotificationRecipientResolver.java`, `NotificationDispatchCommand.java`, `NotificationDeliveryResult.java`
- `config/`: `NotificationModuleConfig.java`, `NotificationProperties.java`
- `dto/`: `NotificationResponse.java`

### Supporting Configuration, Tests & Documentation
- `src/main/resources/application.properties`
- `src/test/java/com/example/paylink/notification/NotificationIntegrationTest.java`
- `docs/adr/ADR-001-event-driven-notifications.md`
- `docs/notifications.md`
