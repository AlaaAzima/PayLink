# PayLink Architecture Quality Analysis

**Date:** 2026-12-18  
**Architecture Reference:** [ADR-002](adr/ADR-002-architecture-style-modular-monolith.md), [ADR-003](adr/ADR-003-module-communication-and-rabbitmq-evolution.md), [ADR-004](adr/ADR-004-data-ownership-and-financial-ledger.md)

---

## 1. Performance (`NFR-2`: 100 payments/sec for 60s)

- **Supporting Design Decisions Observed in Code:**
  - **Split Transaction Boundaries (`PaymentServiceImpl` + `PaymentTransactionService`):** External biller HTTP calls (`BillerPaymentPort.pay`) execute cleanly **between** database transactions (`preparePayment` → `holdFundsAndSend` → external HTTP → `applyBillerResult`), preventing slow biller calls (`AquaCo` 2–4s) from holding SQL Server row locks or exhaustion of HikariCP connections.
  - **Async Post-Commit Notifications & RabbitMQ:** `RabbitPaymentOutcomePublisher` and `NotificationModuleConfig` (`notificationTaskExecutor` pool: `core=2, max=8, queue=200`) decouple SMS/Push formatting and retry tracking from payment API response times.
  - **Aggregated SQL Sums & Indexes:** `LedgerEntryRepository` computes balances via grouped `SUM` aggregation (`idx_ledger_wallet_occurred`) instead of loading all entity rows into JVM memory; `payments` and `notifications` define targeted indexes (`uk_payment_idempotency`, `idx_notifications_status_retry`).
- **Existing Limitations & Risks:**
  - `PaymentServiceImpl.callBillerWithTimeout(...)` uses `CompletableFuture.supplyAsync(...)` on the default `ForkJoinPool.commonPool()` combined with blocking `java.net.http.HttpClient.send(...)` (`AbstractHttpBillerAdapter`), which can saturate common-pool threads under high concurrent load to slow billers.
  - Under `100 TPS` for the *same* hot wallet (`agent` or test account), `WalletRepository.findByIdForUpdate` serializes ledger appends at the SQL Server row lock level.
  - `payment.createPayment(...)` performs multiple sequential DB transactions (`prepare` → `hold` → `applyResult`) plus audit inserts (`AuditLogService`) synchronously on the request thread.
- **Practical Improvements:**
  - Replace `commonPool()` in `callBillerWithTimeout` with a dedicated bounded `ExecutorService` / HTTP connection pool or Java 21 virtual threads.
  - Spread load across distinct customer wallets (realistic multi-user distribution) during throughput tests and tune HikariCP `maximum-pool-size` and SQL Server connection pool size for 100 TPS bursts.

## 2. Availability (`NFR-3`: Biller Fault Isolation & Recovery)

- **Supporting Design Decisions Observed in Code:**
  - **Bounded Timeouts & Non-Speculative Unknown Handling:** `AbstractHttpBillerAdapter` enforces `connect-timeout=3s` and `request-timeout=10s` (`application.properties`); `PaymentServiceImpl` wraps biller calls in a `10s` timeout and transitions timed-out calls to `UNKNOWN` while keeping funds safely held rather than failing ambiguously.
  - **Independent Retries & Async Callbacks:** `PaymentRetryScheduler` and `BillerRetryScheduler` re-query `UNKNOWN` payments (`1m`, `5m`, `15m`) before handing off to nightly `ReconciliationJob` (`01:00 Africa/Cairo`).
  - **Channel & Broker Fault Isolation (`Hard Case #5`):** RabbitMQ queues configure dead-letter exchanges (`paylink.events.dlx` → `.dlq`), `NotificationServiceImpl` catches per-channel provider failures independently and retries `1 + 3` times (`UNDELIVERED`), and `RabbitPaymentOutcomePublisher` catches broker outages so payments still commit cleanly.
- **Existing Limitations & Risks:**
  - Single-instance monolith deployment in `docker-compose.yml`: no multi-replica load balancer, circuit breaker (e.g., Resilience4j around repeatedly failing billers), or JVM failover.
  - Narrow crash window between DB commit (`AFTER_COMMIT`) and RabbitMQ message publish (addressed later via Transactional Outbox).
- **Practical Improvements:**
  - Add per-biller Circuit Breaker + Bulkhead isolation so a down biller fails fast without waiting 10s on every thread.
  - Deploy 2+ stateless backend instances behind NGINX/ALB pointing to a clustered SQL Server and RabbitMQ cluster in cloud environments.

## 3. Modifiability (`NFR-4`: Zero Core Changes for Biller Onboarding)

- **Supporting Design Decisions Observed in Code:**
  - **Protocol Adapter + Discovery List (`BillerAdapter`):** `BillerIntegrationService` discovers all Spring `@Component` `BillerAdapter` beans (`ElectroCoAdapter`, `AquaCoAdapter`, `TopUpNetAdapter`) via `supports(billerName)`. Proved by **ElectroCo v2** (piasters + renamed fields + HMAC-SHA256 signing isolated strictly in `ElectroCoAdapter`).
  - **Strategy + Factory + Chain + Observer Patterns:** Fee rules (`FeeStrategy` + `FeeStrategyResolver`), fraud rules (`FraudCheckHandler` chain), payment lifecycle transitions (`PaymentState` + `PaymentStateFactory`), and notification channels (`NotificationChannelSender`) all isolate variation behind interfaces.
  - **Externalized Runtime Configuration:** `AdminConfigController` / `AdminConfigService` allows live updates to fees, promotions, and daily limits in DB (`fee_rules`, `promotions`, `system_configs`) without redeployment (`FR-24`).
- **Existing Limitations & Risks:**
  - `ReconciliationConfiguration` hardcodes parser map keys (`ELECTROCO`, `AQUACO`, `TOPUPNET`, `ELECTRO`, `AQUA`) when wiring `ReconciliationService`.
  - No automated ArchUnit test enforces module package boundaries on every CI run.
- **Practical Improvements:**
  - Auto-discover `SettlementParser` beans (mirroring `BillerAdapter`) by biller key and add ArchUnit module-dependency tests to CI.
