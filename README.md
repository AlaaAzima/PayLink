# PayLink — Digital Wallet & Utility Bill-Payment Backend

PayLink is a Spring Boot backend system for utility bill payments and digital wallets in Egypt. It enables **Customers** and **Retail Agents** to manage EGP wallets, perform live bill inquiries, pay bills across heterogeneous billers (**ElectroCo v2** REST/JSON with HMAC-SHA256 signing & piasters, **AquaCo** SOAP/XML, and **TopUpNet** asynchronous REST + callbacks), calculate dynamic service fees and agent commissions, enforce fraud/velocity limits, record immutable ledger & audit trails, send asynchronous payment outcome notifications, and run nightly settlement reconciliation.

---

## Key Features

- **Accounts & Wallets (`com.example.paylink.AccountsAndWallet`)**: Customer (`BASIC` 5,000.00 EGP/day, `VERIFIED` 30,000.00 EGP/day) and Agent registration, verification upgrades, EGP wallets, append-only immutable ledger entries (derived `available`, `held`, and `total` balances), pessimistic wallet locking, card/agent top-ups, holds, final charges, releases, and refunds.
- **Biller Catalog (`com.example.paylink.BillerCatalog`)**: Admin CRUD & enable/disable controls for utility billers, services, dynamic required input fields (`meterNumber`, `accountNumber`, `phoneNumber`), and min/max payment limits.
- **Biller Integration (`com.example.paylink.BillerIntegration`)**: Protocol-isolated adapters (`ElectroCoAdapter` v2 with piaster conversion & `X-ElectroCo-Signature` HMAC-SHA256, `AquaCoAdapter` SOAP/XML, `TopUpNetAdapter` async + duplicate-safe callback endpoint), 10s live timeout handling, and scheduled `UNKNOWN` status re-queries (`1m`, `5m`, `15m`).
- **Payment Processing (`com.example.paylink.payment`)**: Strict State-pattern lifecycle (`INITIATED` → `FUNDS_HELD` → `SENT_TO_BILLER` → `COMPLETED` / `FAILED` → `REFUNDED`, `REJECTED`, `UNKNOWN`), request-fingerprinted idempotency keys, split transaction boundaries (no DB lock held during external HTTP calls), and `1..3` retry scheduling.
- **Fees & Commissions (`com.example.paylink.FeesAndCommissions`)**: Fixed (`2.50 EGP`), Percentage (`1.5%`, min `1.00 EGP`), Tiered (`2.00` ≤ `200.00` / `4.00` > `200.00` EGP), zero-fee time-boxed promotions, and `40%` agent commission with `HALF_EVEN` rounding and refund clawback.
- **Fraud Checks (`com.example.paylink.fraud`)**: Chain of Responsibility enforcing permanent/manual blocks, velocity rate limits (`>5` attempts in `60s` → `10m` block), single-payment limits (`5.00`–`10,000.00 EGP`), and tier daily limits.
- **Notifications (`com.example.paylink.notification`)**: Post-commit event-driven dispatch over **SMS**, **Push**, and optional **Email** with reusable templates, deduplication, and `FR-23` retries (`1` initial attempt + `3` retries → `UNDELIVERED`).
- **Reconciliation (`com.example.paylink.Reconciliation`)**: Nightly (`01:00 Africa/Cairo`) and on-demand settlement CSV ingestion, `UNKNOWN` resolution, discrepancy persistence (`STATUS_MISMATCH`, `AMOUNT_MISMATCH`, etc.), and Support review workflows.
- **Audit, Admin & Support (`audit`, `admin`, `support`)**: Append-only audit logs (`audit_records`), live fee/limit/promotion runtime updates, account block/unblock, payment reference lookup, and customer refund approval.
- **Interactive Web Console & OpenAPI**: Built-in Web UI at `/` (`static/index.html`) and OpenAPI/Swagger UI.

---

## Technology Stack

- **Language & Framework:** Java 21, Spring Boot 4.2.0 (Web MVC, Data JPA, Validation, Actuator, AMQP/RabbitMQ)
- **Database & Migrations:** Microsoft SQL Server 2022 (runtime), Flyway (`V1__initial_schema.sql`, `V2__reconciliation.sql`), H2 in MSSQLServer compatibility mode (automated tests)
- **API Docs:** `springdoc-openapi-starter-webmvc-ui` 3.0.0 (`/swagger-ui/index.html`, `/v3/api-docs`)
- **Quality & Coverage:** Maven Wrapper (`./mvnw`), Checkstyle (`google_checks.xml`), JaCoCo (`0.8.14`)
- **Containers:** Docker & Docker Compose (`app`, `db`, `rabbitmq`, `electroco-mock`, `aquaco-mock`, `topupnet-mock`)

---

## Prerequisites

- **Option A (Recommended — Full Stack with Docker):**
  - [Docker](https://docs.docker.com/get-docker/) and Docker Compose v2 (`docker compose`)
- **Option B (Local Maven Build & Tests without Docker):**
  - JDK 21 (or JDK 17 with `-Dmaven.compiler.release=17` for local compilation/testing when only JDK 17 is installed)
  - Maven Wrapper included (`./mvnw` on Linux/macOS, `.\mvnw.cmd` on Windows)
  - Microsoft SQL Server 2022 (only required when running the Spring Boot app outside H2 tests)

---

## Quick Start (Docker Compose — Two Commands)

Start SQL Server 2022, the three mock biller servers (`ElectroCo`, `AquaCo`, `TopUpNet`), and the PayLink backend:

```bash
docker compose up --build
```

Verify the application is ready and open it in your browser:

- **Web Console:** http://localhost:8080/
- **Swagger UI (OpenAPI):** http://localhost:8080/swagger-ui/index.html
- **OpenAPI JSON:** http://localhost:8080/v3/api-docs
- **Health Check (Actuator):** http://localhost:8080/actuator/health
- **RabbitMQ Management UI:** http://localhost:15672 (`paylink` / `paylink123`)

Wait until `paylink-sqlserver` passes its health check and Flyway applies `V1` + `V2` migrations (first startup may take ~30–60 seconds while SQL Server initializes).

---

## Architecture & Container Services

`docker-compose.yml` launches the following containers:

| Service | Container Name | Host Port | Purpose |
| :--- | :--- | :--- | :--- |
| `db` | `paylink-sqlserver` | `14333` | Microsoft SQL Server 2022 (`sa` / `StrongPassword123!`) |
| `rabbitmq` | `paylink-rabbitmq` | `5672`, `15672` | RabbitMQ 3.13 broker + Management UI (`paylink` / `paylink123`) |
| `electroco-mock` | `paylink-electroco-mock` | `8091` | Mock ElectroCo v2 REST/JSON server (piasters + HMAC-SHA256) |
| `aquaco-mock` | `paylink-aquaco-mock` | `8092` | Mock AquaCo SOAP/XML server (`DELAY_MS=3000` default) |
| `topupnet-mock` | `paylink-topupnet-mock` | `8093` | Mock TopUpNet async REST server + delayed callback (`CALLBACK_DELAY_MS=120000`) |
| `app` | `paylink-backend` | `8080` | PayLink Spring Boot backend + Web Console |

---

## Environment Variables & Configuration

All defaults are defined in `src/main/resources/application.properties` and overridden for containers in `docker-compose.yml`.

| Variable | Default (Local) | Docker Compose Value | Description |
| :--- | :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | `jdbc:sqlserver://localhost:14333;databaseName=master;encrypt=true;trustServerCertificate=true` | `jdbc:sqlserver://db:1433;databaseName=master;...` | SQL Server JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | `sa` | `sa` | SQL Server login |
| `SPRING_DATASOURCE_PASSWORD` | `StrongPassword123!` | `StrongPassword123!` | SQL Server password |
| `SPRING_FLYWAY_BASELINE_ON_MIGRATE` | `true` | `true` | Enables Flyway baseline on existing schemas |
| `SPRING_FLYWAY_BASELINE_VERSION` | `0` | `0` | Flyway baseline version |
| `PAYLINK_MESSAGING_BROKER_ENABLED` | `true` | `true` | Routes Notifications & Reconciliation events through RabbitMQ |
| `SPRING_RABBITMQ_HOST` | `localhost` | `rabbitmq` | RabbitMQ broker hostname |
| `SPRING_RABBITMQ_PORT` | `5672` | `5672` | RabbitMQ AMQP port |
| `SPRING_RABBITMQ_USERNAME` | `paylink` | `paylink` | RabbitMQ username |
| `SPRING_RABBITMQ_PASSWORD` | `paylink123` | `paylink123` | RabbitMQ password |
| `ELECTROCO_BASE_URL` | `http://localhost:8091` | `http://electroco-mock:8091` | ElectroCo v2 mock endpoint |
| `ELECTROCO_SIGNING_SECRET` | `electroco-v2-shared-secret` | *(default)* | Shared HMAC-SHA256 secret for ElectroCo v2 |
| `AQUACO_BASE_URL` | `http://localhost:8092` | `http://aquaco-mock:8092` | AquaCo SOAP mock endpoint |
| `TOPUPNET_BASE_URL` | `http://localhost:8093` | `http://topupnet-mock:8093` | TopUpNet async mock endpoint |
| `PAYLINK_CALLBACK_BASE_URL` | `http://localhost:8080` | `http://app:8080` | Base URL sent to TopUpNet for async callbacks |

Mock biller container behavior flags (configured in `docker-compose.yml` or overridden per run):
- `BILLER_TYPE`: `ELECTROCO`, `AQUACO`, or `TOPUPNET`
- `DELAY_MS`: Artificial response delay in ms (e.g., set `12000` on `electroco-mock` to test Hard Case #2 timeouts)
- `FAIL_INQUIRY` / `FAIL_PAYMENT`: `true` / `false` to simulate biller errors
- `CALLBACK_DELAY_MS` / `CALLBACK_STATUS` / `DUPLICATE_CALLBACK`: Configure `topupnet-mock` async callback timing and duplicates

---

## Database & Mock Billers Setup

### Database Migrations (Flyway)
Schema creation runs automatically on startup via Flyway (`src/main/resources/db/migration/`):
- `V1__initial_schema.sql`: Core relational schema (`verification_levels`, `wallets`, `customers`, `agents`, `ledger_entries`, `BILLERS`, `BILLER_SERVICES`, `payments`, `payment_state_transitions`, `payment_velocity_blocks`, `biller_pending_retry`, `biller_callback_receipt`, `notifications`, `audit_records`, `fee_rules`, `promotions`, `system_configs`, `refund_requests`).
- `V2__reconciliation.sql`: Settlement files and reconciliation exception tables (`settlement_files`, `reconciliation_reports`, `reconciliation_discrepancies`).

On startup, `VerificationLevelInitializer`, `PlatformWalletInitializer`, `MockBillerCatalogInitializer`, and `AdminConfigInitializer` idempotently seed tiers (`BASIC`, `VERIFIED`), the platform revenue wallet, the 3 mock billers, and default fee rules.

### Running Locally Without Docker for Backend (Hybrid Mode)
If you want to run the dependencies in Docker and the Spring Boot backend via Maven:

```bash
docker compose up -d db rabbitmq electroco-mock aquaco-mock topupnet-mock
./mvnw spring-boot:run
```

On Windows PowerShell with JDK 17 installed locally:
```powershell
.\mvnw.cmd spring-boot:run "-Dmaven.compiler.release=17"
```

---

## Running Tests & Quality Checks

Automated unit and integration tests use H2 (`MODE=MSSQLServer`) configured in `src/test/resources/application-test.properties` and require no external database container.

```bash
# Run full test suite and generate JaCoCo coverage report
./mvnw clean test

# Run Checkstyle verification
./mvnw checkstyle:check
```

Windows PowerShell (when compiling under JDK 17):
```powershell
.\mvnw.cmd clean test "-Dmaven.compiler.release=17" checkstyle:check
```

- **JaCoCo HTML Coverage Report:** `target/site/jacoco/index.html`

---

## Stopping the System

```bash
# Stop containers while preserving volumes/state
docker compose down

# Stop and remove containers, networks, and database volumes (clean reset)
docker compose down -v
```

---

## Key REST API Groups

Explore full interactive schemas at http://localhost:8080/swagger-ui/index.html:

- **Accounts & Wallets:** `/api/customers/**`, `/api/agents/**`, `/api/wallets/**`
- **Biller Catalog & Integration:** `/api/billers/**`, `/api/biller-integration/**`
- **Payments & Callbacks:** `/api/payments/**` (`POST /api/payments`, `POST /api/payments/inquiry`, `POST /api/payments/reference/{reference}/biller-callback`)
- **Notifications:** `/api/notifications/payment/{paymentId}`, `/api/notifications/customer/{customerId}`
- **Support & Refunds:** `/api/support/**`, `POST /api/payments/{paymentId}/refund-requests`
- **Admin Config & Reports:** `/api/admin/config/**`, `/api/admin/reports/daily-totals`
- **Reconciliation & Audit:** `/api/reconciliation/**`, `/api/audit-logs`

---

## Troubleshooting

1. **Port `8080`, `14333`, `8091–8093` already in use:**
   - Stop existing local Java/Docker processes or run `docker compose down` before restarting.
2. **SQL Server container exits or `app` fails to connect on first boot:**
   - SQL Server 2022 requires at least `2 GB` RAM allocated to Docker Desktop and takes ~20–40 seconds before `sqlcmd` passes the health check. Check logs with `docker compose logs -f db`.
3. **Compilation fails locally with `release version 21 not supported`:**
   - Local environment uses JDK 17; run Maven commands with `"-Dmaven.compiler.release=17"`, or run inside Docker (`Dockerfile` uses `maven:3.9.9-eclipse-temurin-21`).
4. **TopUpNet async callbacks do not reach backend when running backend outside Docker:**
   - Ensure `PAYLINK_CALLBACK_BASE_URL` points to an address reachable from the `topupnet-mock` container (for example, `http://host.docker.internal:8080` when `app` runs on the host and mocks run in Docker).
5. **ElectroCo returns `401 INVALID_SIGNATURE`:**
   - Verify `ELECTROCO_SIGNING_SECRET` matches across `app` and `electroco-mock` (default: `electroco-v2-shared-secret`).
