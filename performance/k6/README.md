# PayLink NFR-2 Load Testing with k6

This directory contains the k6 load test script targeting **NFR-2**:

> Sustain **100 payments per second** for **60 consecutive seconds** (`6,000` total payment requests) against the live PayLink stack and mock billers (`ElectroCo`).

## Prerequisites

1. Start PayLink and all dependencies (`db`, `rabbitmq`, mock billers, `app`):
   ```bash
   docker compose up --build -d
   ```
2. Wait until `http://localhost:8080/actuator/health` reports `"status":"UP"`.
3. Ensure [k6](https://k6.io/docs/get-started/installation/) is installed locally (or run via the official `grafana/k6` Docker image).

## Why Customer Pooling Is Used

PayLink's Fraud Checks module rejects more than **5 payment attempts in 60 seconds** per customer (`FR-19` / `Q9`). In `setup()`, the script creates a pool of `1,500` distinct customers (`POST /api/customers`) and credits each with `500.00 EGP` (`POST /api/wallets/customer/{customerId}/top-up/card` with `X-Customer-Id` ownership header). Across `6,000` payments, each customer executes at most `4` payments of `10.00 EGP` principal + `2.50 EGP` ElectroCo fee, exercising genuine end-to-end payment settlement without tripping velocity blocks.

## Execution Commands

### Option A — Local k6 CLI
```bash
k6 run performance/k6/paylink-nfr2-load-test.js
```

### Option B — k6 via Docker (No Host Install Required)
Against the Docker Compose stack (recommended on Windows/macOS Docker Desktop):
```powershell
Get-Content performance\k6\paylink-nfr2-load-test.js -Raw | docker run --rm -i --network paylink_default -e PAYLINK_BASE_URL=http://app:8080 grafana/k6 run -
```
On Linux with host networking:
```bash
docker run --rm --network host -i grafana/k6 run - < performance/k6/paylink-nfr2-load-test.js
```
Against an app running directly on the host (e.g., from IntelliJ on port `8080`) on Windows/macOS:
```powershell
Get-Content performance\k6\paylink-nfr2-load-test.js -Raw | docker run --rm -i --add-host=host.docker.internal:host-gateway -e PAYLINK_BASE_URL=http://host.docker.internal:8080 grafana/k6 run -
```

### Configurable Environment Overrides
- `PAYLINK_BASE_URL` (default: `http://localhost:8080`)
- `TARGET_RPS` (default: `100`)
- `TEST_DURATION` (default: `60s`)
- `CUSTOMER_POOL_SIZE` (default: `1500`)
