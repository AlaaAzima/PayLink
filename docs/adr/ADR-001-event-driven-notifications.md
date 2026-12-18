# ADR-001: Event-Driven Notifications Architecture

- **Status:** Accepted (Phase 2 Initial Baseline — Evolved to RabbitMQ Broker in [ADR-003](ADR-003-module-communication-and-rabbitmq-evolution.md))
- **Date:** 2026-12-15 (Updated 2026-12-18)
- **Module:** Notifications (`com.example.paylink.notification`)
- **Related Requirements:** `FR-22`, `FR-23`, Student Brief §2.6, §2.7 (Hard Case #5), §3.1, §3.4, Team Decision `Q6`

> **Evolution Note (2026-12-18):** The Payment Processing module (`com.example.paylink.payment`), Flyway migrations (`V1__initial_schema.sql`, `V2__reconciliation.sql`), and RabbitMQ broker integration (`paylink.events` topic exchange) are now implemented. In runtime/Docker Compose (`paylink.messaging.broker.enabled=true`), `RabbitPaymentOutcomePublisher` relays committed `PaymentOutcomeEvent` messages after commit to RabbitMQ and `RabbitPaymentOutcomeConsumer` dispatches them into `NotificationServiceImpl` with DLQ support, exactly realizing Section 6 of this ADR. See [ADR-003](ADR-003-module-communication-and-rabbitmq-evolution.md) for the broker topology and Reconciliation integration.

---

## 1. Context

PayLink requires customers to receive **SMS and Push notifications** when a bill payment reaches a definitive outcome (`Completed` or `Failed`), while also supporting an **Email** channel abstraction and **reusable message templates** (`FR-22`, Brief §3.1).

Key constraints derived from the Student Brief and repository inspection:

1. **Isolation from Payment Commit (Hard Case #5):** If an external notification provider (e.g., SMS gateway) is down or times out, the payment must still remain `Completed` (or `Failed` / `Refunded`). Notification failures must **never** roll back or alter payment or wallet ledger state.
2. **Definitive Outcomes Only (`Q6`):** No SMS or push notification may be sent while a payment is in `Unknown`. Notifications are triggered only on definitive `Completed` or `Failed` outcomes.
3. **Retry & Dead-Letter State (`FR-23`, Brief §2.6):** Failed deliveries must be retried up to **3 times**, after which the notification record must be marked **`UNDELIVERED`**.
4. **Design Pattern (`§3.4`):** The **Observer** pattern must be applied meaningfully to decouple Payment Processing from notification dispatch.
5. **Architecture Evolution (`§3.4` & Phase 2 Deliverable #4):** PayLink begins as a modular monolith in Spring Boot (`4.2.0`) with Microsoft SQL Server (`2022`), then evolves at least Notifications (and Reconciliation) toward an event-driven or broker-backed / service-based architecture.
6. **Initial Baseline at Design Time:**
   - Both `com.example.paylink.notification` and `com.example.paylink.payment` started as empty `.gitkeep` placeholders.
   - No `ApplicationEventPublisher`, `@TransactionalEventListener`, or external message broker (Kafka/RabbitMQ) existed in `pom.xml` or `docker-compose.yml`.
   - `Customer` stores `customerId` and a single login `identifier` rather than separate `phoneNumber`, `email`, and `pushDeviceToken` fields.
   - *(Note: `com.example.paylink.notification` is now implemented against this ADR; `com.example.paylink.payment` remains unimplemented pending the Payment Processing module.)*

---

## 2. Decision

Adopt a **Transactional In-Application Event-Driven Observer Architecture backed by Persistent Notification Records** as the Phase 2 initial architecture:

1. **Observer via Spring Application Events (`ApplicationEventPublisher` + `@TransactionalEventListener`):**
   - Payment Processing publishes an immutable `PaymentOutcomeEvent` (`PAYMENT_COMPLETED` or `PAYMENT_FAILED`) inside an active transaction upon reaching a definitive outcome.
   - The Notifications module registers `PaymentOutcomeNotificationListener` (`@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)`) combined with `@Async("notificationTaskExecutor")`.
   - Setting `fallbackExecution = false` guarantees events are processed strictly after a successful transaction commit; notification failures execute asynchronously in separate persistence calls and cannot roll back committed payment or ledger state.
2. **Persistent Notification Records & Idempotency:**
   - Upon receiving `PaymentOutcomeEvent`, `NotificationServiceImpl` creates persistent `notifications` rows (`SMS` and `PUSH` enabled by default per `FR-22`; `EMAIL` disabled unless `paylink.notifications.channels.email-enabled=true`) with initial `PENDING` status, `delivery_attempts = 0`, and `retry_count = 0`, guarded by unique constraint `uk_notification_payment_channel_outcome` on `(payment_id, channel, outcome)` so duplicate events never create duplicate deliveries.
3. **Retry Semantics & Terminal Status (`FR-23`):**
   - A failed initial delivery sets `delivery_attempts = 1`, `retry_count = 0`, and status `FAILED` with `next_retry_at = attemptedAt + retryDelay`.
   - Up to `maxRetries = 3` retries are executed by `NotificationRetryScheduler` (`delivery_attempts = 2, 3, 4` and `retry_count = 1, 2, 3`), totaling **4 maximum delivery attempts** before transitioning to `UNDELIVERED`.
4. **Separation of Orchestration, Templates, Recipient Resolution, and Channel Providers:**
   - **Orchestration (`NotificationService` / `NotificationServiceImpl`):** Coordinates deduplication, per-channel failure isolation, template rendering, attempt/retry state transitions, and persistence.
   - **Templates (`NotificationTemplateRenderer` / `DefaultNotificationTemplateRenderer`):** Renders externalized `NotificationProperties.Templates` into `NotificationMessage` with safe variable fallbacks.
   - **Recipient Resolution (`NotificationRecipientResolver` / `MockNotificationRecipientResolver`):** Abstracts recipient lookup without assuming `Customer.identifier` is a phone number or email.
   - **Channel Strategy (`NotificationChannelSender`):** Replaceable ports implemented by `MockSmsNotificationSender`, `MockPushNotificationSender`, and `MockEmailNotificationSender` under `paylink.notifications.providers.mode=mock`.

---

## 3. Why This Fits PayLink

- **Zero Coupling to Payment Processing:** Payment Processing only publishes a clean event contract (`PaymentOutcomeEvent`) and does not import `NotificationChannelSender`, template logic, or retry state.
- **Exact Alignment with Existing Stack:** Uses Spring Boot's built-in `ApplicationEventPublisher`, `@TransactionalEventListener`, `@Async`, `@Scheduled`, and JPA/SQL Server already present in `pom.xml` without introducing unrequested broker dependencies prematurely.
- **Safety Guarantees:**
  - `AFTER_COMMIT` ensures notifications are never dispatched for rolled-back payment transactions.
  - Persistent status tracking prevents silent message loss across retry intervals (`1..3` retries -> `UNDELIVERED`) and guarantees operational auditability (`NOTIFICATIONS` table in `ERD.mmd`).
  - Unique `(payment_id, channel, outcome)` deduplication protects against duplicate callbacks or event replays (`FR-14`, Hard Case #6).

---

## 4. Alternatives Considered

### Alternative A: Direct Synchronous Call from Payment Processing to `NotificationService`
- **How it works:** Payment Processing injects `NotificationService` and invokes it directly at the end of `completePayment` / `failPayment`.
- **Rejected because:**
  - Tightly couples Payment Processing to Notification availability and latency.
  - Violates the Observer design pattern requirement (`§3.4`).
  - Risks holding database connections/locks open during slow SMS gateway calls or rolling back a committed payment if exception boundaries are misconfigured.

### Alternative B: Immediate External Message Broker (RabbitMQ or Apache Kafka)
- **How it works:** Add broker containers to `docker-compose.yml`, Spring AMQP/Kafka starters to `pom.xml`, and JSON serialization/consumer groups immediately.
- **Rejected as Step 1 because:**
  - `payment` module and SQL schema migrations do not exist yet; introducing broker operations now adds heavy infrastructure overhead before core event producers exist.
  - Keeping an explicit `PaymentOutcomeEvent` contract allows Step 1 to run cleanly inside the modular monolith and seamlessly bridge to a broker when evolving Notifications (`§3.4`).

---

## 5. Trade-Offs and Limitations

| Trade-off / Limitation | Impact | Mitigation |
| :--- | :--- | :--- |
| **In-memory async event loss on crash** | If the JVM crashes strictly between payment commit (`AFTER_COMMIT`) and inserting the `NOTIFICATIONS` row, an in-memory event could be lost. | Keep event listener persistence lightweight (`PENDING` insert only before external I/O), or introduce a Transactional Outbox table populated inside the payment transaction before moving to an external broker. |
| **Missing customer contact destination fields** | `Customer` currently stores only `identifier` (`Customer.java`), which may be a phone number or email, and has no push token field. | Define a recipient contact lookup port/adapter and align with Accounts & Wallet before building real HTTP/SMS/Push delivery. |
| **Shared SQL Server schema lifecycle** | Currently `spring.jpa.hibernate.ddl-auto=update` is used with no Flyway/Liquibase migrations. | Adopt versioned schema migrations (Flyway/Liquibase) before adding production `NOTIFICATIONS` unique constraints and indexes. |

---

## 6. Evolution Path to a Message Broker (`§3.4`)

The design foundation intentionally isolates transport from domain logic so Notifications can evolve to RabbitMQ, Kafka, or a standalone container service with minimal code changes:

1. **Event Contract Compatibility:** `PaymentOutcomeEvent` is a flat, immutable value record containing primitive/standard JSON-serializable types (`eventId`, `paymentId`, `paymentReference`, `customerId`, `billerName`, `totalAmount`, `currency`, `outcome`, `failureReason`, `occurredAt`).
2. **Producer Evolution (Payment Processing):**
   - Replace direct `ApplicationEventPublisher.publishEvent(event)` with a **Transactional Outbox** relay (or broker template `KafkaTemplate` / `RabbitTemplate` triggered after commit) publishing `PaymentOutcomeEvent` to a `paylink.payment.outcomes` topic/exchange.
3. **Consumer Evolution (Notifications):**
   - Add a `@KafkaListener` / `@RabbitListener` adapter that forwards incoming `PaymentOutcomeEvent` payloads straight into `NotificationService.handlePaymentOutcome(event)`.
   - Existing `NotificationTemplateRenderer`, deduplication logic, retry/status transitions (`PENDING -> SENT / FAILED -> UNDELIVERED`), and `NotificationChannelSender` implementations remain **unchanged**.
4. **Deployment Evolution:** Package `com.example.paylink.notification` as an independent Spring Boot service with its own `Dockerfile` and broker service added to `docker-compose.yml`.
