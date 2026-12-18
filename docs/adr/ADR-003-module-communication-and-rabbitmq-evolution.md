# ADR-003: Module Communication — Sync Ports for Financial Core and RabbitMQ Broker for Domain Events

- **Status:** Accepted (Evolves [ADR-001](ADR-001-event-driven-notifications.md))
- **Date:** 2026-12-18
- **Scope:** Cross-module communication (`payment`, `AccountsAndWallet`, `BillerCatalog`, `BillerIntegration`, `FeesAndCommissions`, `fraud`, `notification`, `Reconciliation`)
- **Related Requirements:** Student Brief §2.2, §2.7 (Hard Case #5 & #6), §3.4, Phase 2 Deliverable #4, `FR-22`, `FR-23`, `FR-26`

---

## 1. Context and Problem

PayLink modules have two fundamentally different communication profiles:

1. **Pre-authorization & Financial Settlement Path (`PaymentServiceImpl` / `PaymentTransactionService`):**
   - Requires immediate synchronous answers before money can move: catalog validation (`PaymentCatalogPort`), fee calculation (`PaymentFeePort`), fraud check (`FraudCheckService`), pessimistic wallet hold/charge/release (`PaymentWalletService`, `WalletLedgerService`), and biller dispatch (`BillerPaymentPort`).
2. **Post-Commit Side Effects & Operational Events (`Notifications` & `Reconciliation`):**
   - Dispatching SMS/Push notifications (`PaymentOutcomeEvent`) when a payment reaches `COMPLETED`, `REFUNDED`, or `REJECTED`.
   - Emitting `ReconciliationCompleted` notifications when nightly/on-demand reconciliation completes (`ReconciliationService`).

Previously, both Notifications and Reconciliation used **in-process Spring `ApplicationEventPublisher`** events (`PaymentOutcomeNotificationListener` and `SpringReconciliationEventPublisher` → `ReconciliationEventLogger`). While functional inside one JVM, internal Spring events vanish if the process crashes after transaction commit and do not demonstrate external broker infrastructure as required by Brief §3.4 and Phase 2 Deliverable #4.

---

## 2. Considered Alternatives

### Alternative A: Keep All Communication Synchronous (Direct Method Calls Only)
- **Advantages:** Simplest call stack; easy step-through debugging.
- **Disadvantages:** Couples payment latency and availability to SMS/Push providers (`Hard Case #5`), violates Observer & event-driven architecture requirements (`§3.4`), and does not separate operational reporting from reconciliation transaction execution.

### Alternative B: Keep Only In-Process Spring `ApplicationEventPublisher`
- **Advantages:** Zero external broker container (`docker-compose.yml` stays smaller); zero serialization boilerplate.
- **Disadvantages:** Events exist only in JVM heap memory; no durable queue or dead-letter queue inspection (`15672` Management UI); fails the Phase 2 Deliverable #4 evolution from in-app events to an external message broker.

### Alternative C: Hybrid Synchronous Ports (Core Payment) + RabbitMQ AMQP Broker (Notifications & Reconciliation) (Chosen)
- **Advantages:**
  - Keeps synchronous queries/holds strictly transactional and fast in-process via narrow ports.
  - Evolves `PaymentOutcomeEvent` (Notifications) and `ReconciliationCompleted` (Reconciliation) onto **RabbitMQ** (`rabbitmq:3.13-management-alpine`) using durable topic exchange `paylink.events`, durable queues, JSON serialization (`JacksonJsonMessageConverter`), consumer retries (`3` attempts), and dead-letter exchange `paylink.events.dlx` (`.dlq` queues).
  - Preserves transactional commit safety: `RabbitPaymentOutcomePublisher` runs on `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)` and `RabbitReconciliationEventPublisher` uses `TransactionSynchronization.afterCommit()` when a transaction is active.
  - Allows H2 unit/integration tests to switch cleanly (`paylink.messaging.broker.enabled=false`) to internal relays while also providing broker-mode tests (`BrokerModeWiringAndHealthIntegrationTest`, `RabbitMessagingTopologyAndConverterTest`, `RabbitBrokerProducersAndConsumersTest`).
- **Disadvantages:**
  - Adds a RabbitMQ container to `docker-compose.yml` (~10–15s startup delay) and requires AMQP connection configuration.
  - Still retains a narrow JVM crash window between DB commit and `RabbitTemplate.convertAndSend(...)` unless paired with a persistent Transactional Outbox table.

---

## 3. Decision

Adopt the **Hybrid Synchronous Port + Post-Commit RabbitMQ Broker** communication model:

1. **Synchronous In-Process Ports** remain for:
   - `PaymentCatalogPort`, `PaymentFeePort`, `FraudCheckService`, `PaymentWalletService`, `WalletLedgerService`, `BillerPaymentPort`, `PaymentResultPort`, `AuditLogService`, `InternalPaymentProvider`, `UnknownPaymentResolver`.
2. **RabbitMQ Broker (`com.example.paylink.messaging`)** handles asynchronous domain events when `paylink.messaging.broker.enabled=true` (default in runtime & `docker-compose.yml`):
   - **Exchange:** `paylink.events` (`TopicExchange`, durable) and `paylink.events.dlx` (`DirectExchange`, durable).
   - **Notifications Flow:** `PaymentTransactionService` → `RabbitPaymentOutcomePublisher` (`AFTER_COMMIT`, `routingKey=payment.outcome`) → `paylink.notifications.payment-outcome.queue` → `RabbitPaymentOutcomeConsumer` → `NotificationServiceImpl` (with DB unique key `uk_notification_payment_channel_outcome` preventing duplicate dispatch on broker redelivery).
   - **Reconciliation Flow:** `ReconciliationService` → `RabbitReconciliationEventPublisher` (`afterCommit`) → `paylink.reconciliation.completed.queue` (`routingKey=reconciliation.completed`) → `RabbitReconciliationEventConsumer` (with bounded in-memory deduplication guard) → `ReconciliationEventLogger`.
   - **Serialization & Retries:** `JacksonJsonMessageConverter` with explicit allowlisted domain packages; Spring AMQP simple listener retries transient consumer exceptions `3` times before dead-lettering (`default-requeue-rejected=false`) to `.dlq` queues.

---

## 4. Consequences and Trade-Offs

- **Positive:** Fulfils Brief §3.4 broker evolution in Docker Compose, isolates notification/reconciliation failures with DLQs, and preserves all `FR-22`, `FR-23`, and `Hard Case #5` guarantees.
- **Negative / Residual Risk:**
  - Not every internal call was pushed onto RabbitMQ (only decoupled event flows were migrated, avoiding added latency on pre-hold checks).
  - Broker connection failure during `publishAfterCommit` is logged (`Hard Case #5`) so a payment commit is never rolled back; recovering missed post-commit publishes during an extended RabbitMQ outage would require adding a DB Transactional Outbox in a future iteration.
