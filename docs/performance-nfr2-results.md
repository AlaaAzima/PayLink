# PayLink Performance Test Report — NFR-2 (`100 TPS x 60s`)

**Date:** 2026-12-18  
**Verification Status:** **PASSED (VERIFIED LIVE)** *(Executed against the full Docker Compose stack: `paylink-backend`, `paylink-sqlserver`, `paylink-rabbitmq`, `paylink-electroco-mock` via `grafana/k6` on network `paylink_default`.)*

---

## 1. Test Script & API Contract

- **Script Path:** [`performance/k6/paylink-nfr2-load-test.js`](../performance/k6/paylink-nfr2-load-test.js)
- **Execution Guide:** [`performance/k6/README.md`](../performance/k6/README.md)
- **Verified Endpoints Used:**
  1. `GET /actuator/health` — confirms `{"status":"UP"}` before load starts.
  2. `POST /api/customers` — registers `1,500` synthetic test customers (`perf-<timestamp>-<i>@paylink.local`).
  3. `POST /api/wallets/customer/{customerId}/top-up/card` (with header `X-Customer-Id: {customerId}`) — credits `500.00 EGP` to each wallet (`idempotencyKey`, `simulateDecline: false`).
  4. `POST /api/payments` — submits `10.00 EGP` `ELECTROCO` / `ELECTRICITY_BILL` payments (`meterNumber`, unique `idempotencyKey`).
- **Configured Thresholds:**
  - `dropped_iterations`: `count == 0`
  - `http_req_failed`: `< 1%`
  - `paylink_payment_error_rate`: `< 1%`
  - `http_req_duration`: `avg < 2000ms`, `p(95) < 2000ms`, `p(99) < 5000ms`
  - `http_req_duration{phase:payment}`: `avg < 2000ms`, `p(95) < 2000ms`, `p(99) < 5000ms`

---

## 2. Target Workload vs. Measured Environment Results

| Field | Value / Status |
| :--- | :--- |
| **Target Environment** | Docker Compose (`paylink-backend`, `paylink-sqlserver`, `paylink-rabbitmq`, `paylink-electroco-mock`) |
| **Target Workload** | `constant-arrival-rate`: `100` req/sec for `60s` (`6,000`+ payment attempts) |
| **Actual Achieved Throughput** | **100.00 iters/s sustained for 60s** (`6,001` complete payment iterations, `0` interrupted, **`dropped_iterations = 0`**; `9,002` total HTTP requests including setup) |
| **Latency Statistics (`POST /api/payments`)** | `avg = 319.11ms`, `med = 160.11ms`, `min = 108.85ms`, `p(90) = 905.36ms`, `p(95) = 1.29s`, `p(99) = 1.89s`, `max = 2.52s` |
| **Latency Statistics (All HTTP incl. Setup)** | `avg = 218.75ms`, `med = 144.11ms`, `p(95) = 1.09s`, `p(99) = 1.76s` |
| **Error Rate** | **`0.00%`** (`http_req_failed`: `0 / 9,002`; `paylink_payment_error_rate`: `0 / 6,001`; `checks_succeeded`: `12,003 / 12,003` = `100.00%`) |
| **NFR-2 Achieved?** | **YES — ALL THRESHOLDS PASSED** |

---

## 3. Root-Cause Bottlenecks Fixed & Verification Command

1. **Root Causes Identified and Resolved:**
   - **SQL Server implicit `nvarchar(4000)` conversion + `RangeS-U` deadlocks:** Added `sendStringParametersAsUnicode=false` to `spring.datasource.url` in `application.properties` and `SPRING_DATASOURCE_URL` in `docker-compose.yml` so queries bind `varchar` parameters matching the schema, eliminating full-table scans and `with (updlock, holdlock, rowlock)` serializable range-lock deadlocks on `PK__payments`.
   - **Single-row `PAYLINK_REVENUE` wallet lock contention:** Removed `PESSIMISTIC_WRITE` locking in `WalletLedgerServiceImpl.creditPlatformFee(...)` (keeping `FEE_CREDIT` append-only with `uk_ledger_event_reference` idempotency).
   - **Biller call thread-pool starvation:** Replaced `ForkJoinPool.commonPool()` in `PaymentServiceImpl.callBillerWithTimeout(...)` and `AbstractHttpBillerAdapter`'s HTTP/1.1 `HttpClient` with Java 21 virtual threads (`Executors.newVirtualThreadPerTaskExecutor()`), and raised `MockBillerServer` socket backlog to `512`.
   - **Covering composite indexes:** Added `V5__performance_indexes.sql` (`payments(customer_id, created_at, state, principal_amount)`, `ledger_entries(wallet_id, entry_type, amount)`, `payment_state_transitions(payment_id, occurred_at)`).
   - **Pool & thread tuning:** Disabled OSIV (`spring.jpa.open-in-view=false`), raised HikariCP (`60` max / `15` min-idle), Tomcat (`250` max threads / `1000` accept-count), `NotificationModuleConfig` (`8..32` threads / `10,000` queue), RabbitMQ listener (`4..16` concurrency / `20` prefetch), and k6 (`preAllocatedVUs: 200`, `maxVUs: 600`).
2. **Verified Execution Command (PowerShell + Docker Compose):**
   ```powershell
   docker compose up --build -d
   Get-Content performance\k6\paylink-nfr2-load-test.js -Raw | docker run --rm -i --network paylink_default -e PAYLINK_BASE_URL=http://app:8080 grafana/k6 run -
   ```
