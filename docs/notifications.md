# Notifications Module Documentation

**Package:** `com.example.paylink.notification`  
**Related Requirements:** `FR-22`, `FR-23`, Student Brief §2.6, §2.7 (Hard Case #5), §3.1, §3.4, Team Decision `Q6`  
**Architecture Decision Record:** [ADR-001-event-driven-notifications.md](adr/ADR-001-event-driven-notifications.md)

---

## 1. Module Responsibility
The Notifications module dispatches customer notifications for definitive payment outcomes (`Completed` and `Failed`), renders reusable message templates across supported channels (`SMS`, `PUSH`, and `EMAIL`), tracks persistent delivery status, retries failed deliveries according to `FR-23`, and prevents duplicate notifications on retried or replayed events.

---

## 2. Event-Driven Flow & Observer Pattern Usage
PayLink applies the **Observer** pattern via domain events (`PaymentOutcomeEvent`) to decouple `Payment Processing` from `Notifications`:

1. **Event Publisher (`PaymentTransactionService`):** Inside an active transaction transitioning a payment to `COMPLETED`, `REFUNDED`, or `REJECTED`, [PaymentTransactionService](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/payment/service/PaymentTransactionService.java) publishes [PaymentOutcomeEvent](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/event/PaymentOutcomeEvent.java) via `ApplicationEventPublisher`. Events are **never** published while a payment is `UNKNOWN` (`Q6`).
2. **Post-Commit RabbitMQ Broker Evolution (`paylink.messaging.broker.enabled=true`, default in runtime & Docker Compose):**
   - [RabbitPaymentOutcomePublisher](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/messaging/RabbitPaymentOutcomePublisher.java) (`@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)`) relays committed events to RabbitMQ exchange `paylink.events` (routing key `payment.outcome`) serialized via `JacksonJsonMessageConverter`.
   - [RabbitPaymentOutcomeConsumer](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/messaging/RabbitPaymentOutcomeConsumer.java) (`@RabbitListener` on durable queue `paylink.notifications.payment-outcome.queue`) invokes `NotificationService.handlePaymentOutcome(event)`, backed by AMQP retry (`3` attempts) and dead-letter queue `paylink.notifications.payment-outcome.dlq`.
3. **In-Process Observer Mode (`paylink.messaging.broker.enabled=false`, used in H2 tests):**
   - [PaymentOutcomeNotificationListener](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/listener/PaymentOutcomeNotificationListener.java) (`@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)` + `@Async("notificationTaskExecutor")`) handles events directly in-process when broker mode is disabled.
4. **Isolation Guarantees:**
   - Rolled-back or non-transactional publications never trigger notification dispatch (`fallbackExecution = false`).
   - Provider or broker failures after commit are isolated so they never roll back committed payment or ledger changes (Hard Case #5).
   - Each enabled channel is processed independently so one failing channel (e.g., SMS outage) does not stop another channel (e.g., Push).

---

## 3. Supported Channels & Provider Configuration
Channel delivery is abstracted behind [NotificationChannelSender](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/channel/NotificationChannelSender.java), with local mock implementations active when `paylink.notifications.providers.mode=mock` (default):

| Channel | Requirement / Default | Mock Provider Class |
| :--- | :--- | :--- |
| `SMS` | `FR-22` — enabled (`true`) | `MockSmsNotificationSender` |
| `PUSH` | `FR-22` — enabled (`true`) | `MockPushNotificationSender` |
| `EMAIL` | Brief §3.1 — disabled unless configured (`false`) | `MockEmailNotificationSender` |

> Mock providers simulate local delivery cleanly and return `MOCK-<CHANNEL>-<UUID>` references; they do **not** transmit real external SMS, push, or email messages.

### Configuration Properties (`application.properties`)
Defined in [NotificationProperties](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/config/NotificationProperties.java) and [application.properties](file:///d:/programming/Java/PayLink/PayLink/src/main/resources/application.properties):

```properties
paylink.notifications.retry.max-retries=3
paylink.notifications.retry.retry-delay=30s
paylink.notifications.retry.scheduler-enabled=true
paylink.notifications.retry.retry-poll-delay=30s
paylink.notifications.channels.sms-enabled=true
paylink.notifications.channels.push-enabled=true
paylink.notifications.channels.email-enabled=false
paylink.notifications.providers.mode=mock
paylink.notifications.providers.sms-sender-id=PayLink
paylink.notifications.providers.push-app-id=paylink-mobile
paylink.notifications.providers.email-from-address=no-reply@paylink.local
```

---

## 4. Message Templates Location & Usage
- **Template Configuration:** `NotificationProperties.Templates` (`paylink.notifications.templates.*`) defines default templates for completed and failed payments across `SMS`, `PUSH`, and `EMAIL`.
- **Renderer:** [DefaultNotificationTemplateRenderer](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/template/DefaultNotificationTemplateRenderer.java) implements [NotificationTemplateRenderer](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/template/NotificationTemplateRenderer.java), formatting placeholders `{paymentReference}`, `{billerName}`, `{totalAmount}` (2-decimal `HALF_EVEN`), `{currency}`, and `{failureReason}` while safely substituting defaults (`"N/A"`, `"EGP"`, `"Payment could not be completed"`) when variables are blank or missing.

---

## 5. Notification Statuses, Persistence & Duplicate Prevention
- **Entity & Table:** [Notification](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/model/Notification.java) maps to table `notifications` (matching `NOTIFICATIONS` in `docs/Design/ERD.mmd`). Schema updates currently rely on Hibernate `ddl-auto=update` (no Flyway/Liquibase migrations exist yet in PayLink).
- **Lifecycle Statuses ([NotificationStatus](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/model/NotificationStatus.java)):**
  - `PENDING`: Record persisted before initial delivery attempt.
  - `SENT`: Delivery succeeded; terminal state (never retried).
  - `FAILED`: Attempt failed and `retryCount < maxRetries`; eligible for retry after `nextRetryAt`.
  - `UNDELIVERED`: Initial attempt plus all `maxRetries` (`3`) retries failed (`deliveryAttempts = 4`, `retryCount = 3`); terminal state (never retried).
- **Duplicate Prevention:** Enforced by DB unique constraint `uk_notification_payment_channel_outcome` on `(payment_id, channel, outcome)`, pre-insert lookup in [NotificationServiceImpl](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/service/NotificationServiceImpl.java), and `DataIntegrityViolationException` handling before calling any channel sender.

---

## 6. Retry Policy (`FR-23`)
PayLink implements **1 initial attempt + up to 3 retries = 4 maximum total delivery attempts**:

1. Initial delivery failure: `deliveryAttempts = 1`, `retryCount = 0`, status = `FAILED`, `nextRetryAt = now + retryDelay`.
2. Retry 1 failure: `deliveryAttempts = 2`, `retryCount = 1`, status = `FAILED`.
3. Retry 2 failure: `deliveryAttempts = 3`, `retryCount = 2`, status = `FAILED`.
4. Retry 3 failure: `deliveryAttempts = 4`, `retryCount = 3`, status = `UNDELIVERED`, `nextRetryAt = null`.

[NotificationRetryScheduler](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/service/NotificationRetryScheduler.java) polls `NotificationRepository.findByStatusAndNextRetryAtLessThanEqualOrderByCreatedAtAsc(FAILED, now)` every `retry-poll-delay` when `scheduler-enabled=true`. Persisted `FAILED` notifications remain in the database across restarts and resume polling when the application restarts.

---

## 7. Local Testing Instructions
Run Notifications unit and integration tests (using `-Dmaven.compiler.release=17` when running on JDK 17):

```powershell
.\mvnw.cmd test "-Dtest=com.example.paylink.notification.*" "-Dmaven.compiler.release=17"
```

Run the full test suite, build package, and Checkstyle:

```powershell
.\mvnw.cmd clean package "-Dmaven.compiler.release=17" checkstyle:check
```

---

## 8. Known Limitations & Remaining Gaps
1. **Customer Contact Fields Missing:** `Customer` stores only a generic `identifier` and no dedicated phone number, email, or push device token fields; [MockNotificationRecipientResolver](file:///d:/programming/Java/PayLink/PayLink/src/main/java/com/example/paylink/notification/channel/MockNotificationRecipientResolver.java) resolves simulated local destinations until real contact fields are added.
2. **Broker Dispatch Crash Window:** While RabbitMQ provides durable queues once a message reaches the broker, there is still a small crash window between database transaction commit and `RabbitTemplate.convertAndSend` if the JVM terminates mid-handoff (a Transactional Outbox table would eliminate this completely).
3. **Mock Providers Only:** `MockSmsNotificationSender`, `MockPushNotificationSender`, and `MockEmailNotificationSender` simulate local dispatch without calling external SMS/FCM/SMTP gateways.
4. **Schema Migrations:** Schema evolution is managed by Flyway (`V1__initial_schema.sql`, `V2__reconciliation.sql`) with `spring.jpa.hibernate.ddl-auto=validate`.
