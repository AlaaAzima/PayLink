# PayLink Performance Test Report — NFR-2 (`100 TPS x 60s`)

**Date:** 2026-12-18  
**Verification Status:** **NOT VERIFIED** *(Script implemented and API contract verified against actual Spring controllers/DTOs, but live load execution could not run in this environment because neither `k6` nor a running Docker Desktop daemon was active.)*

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
  - `http_req_failed`: `< 1%`
  - `paylink_payment_error_rate`: `< 1%`
  - `http_req_duration`: `p(95) < 2000ms`, `p(99) < 5000ms`

---

## 2. Target Workload vs. Measured Environment Results

| Field | Value / Status |
| :--- | :--- |
| **Target Environment** | Docker Compose (`paylink-backend`, `paylink-sqlserver`, `paylink-rabbitmq`, `paylink-electroco-mock`) |
| **Target Workload** | `constant-arrival-rate`: `100` req/sec for `60s` (`6,000` payment attempts) |
| **Actual Achieved Throughput** | **NOT VERIFIED** (Not executed: Docker daemon not running & `k6` CLI absent in local environment) |
| **Latency Statistics (`avg` / `p95` / `p99`)** | **NOT VERIFIED** |
| **Error Rate** | **NOT VERIFIED** |
| **NFR-2 Achieved?** | **NOT VERIFIED** — Do not treat as passed until executed locally against the full Compose stack. |

---

## 3. Observations & Execution Checklist for Team Run

1. Start Docker Desktop / Engine and boot the full stack: `docker compose up --build -d`.
2. Run the k6 test using `k6 run performance/k6/paylink-nfr2-load-test.js` (or `grafana/k6` container).
3. Replace the `NOT VERIFIED` placeholders in Section 2 above with the exact k6 stdout summary (`http_reqs`, `http_req_duration`, `http_req_failed`, `paylink_completed_payments`) before final PDF export.
4. **Known Code Bottleneck to Monitor:** `PaymentServiceImpl.callBillerWithTimeout(...)` currently uses `ForkJoinPool.commonPool()`, and each payment executes 3 sequential DB transactions (`prepare` → `hold` → `applyResult`) plus audit inserts; monitor HikariCP pool saturation and SQL Server CPU during the 60s window.
