# PayLink CI/CD Pipeline, Local Deployment, Health Check, and Rollback Guide

## 1. CI Pipeline (`.github/workflows/ci.yml`)

Triggered on every push to any branch and every pull request targeting `main` (`ubuntu-latest`, JDK 21 Temurin):

1. **Checkstyle (`./mvnw checkstyle:check`):** Verifies formatting and style rules against `google_checks.xml`.
2. **Test Execution & JaCoCo Coverage Gate (`./mvnw clean test jacoco:check`):**
   - Executes all JUnit 5 unit and Spring Boot integration tests (with H2 + Flyway `V1` and `V2`).
   - Generates `target/site/jacoco/` (HTML & XML reports).
   - Enforces the `NFR-6` minimum **70% (`0.70`) line coverage ratio** via `jacoco:check` configured in `pom.xml` without artificial exclusions.
   - Uploads `target/site/jacoco/` as the `jacoco-coverage-report` GitHub Actions artifact (`if: always()`).
3. **Docker Build & Compose Validation:**
   - Runs `docker compose config --quiet`.
   - Builds both `paylink-backend:<sha>`/`:ci` (`./Dockerfile`) and `paylink-mock-billers:<sha>`/`:ci` (`./mock-billers/Dockerfile`).

---

## 2. Local Deployment Workflow (`.github/workflows/deploy-local.yml`)

> **Important Status Note:** As of 2026-12-18, no live GitHub self-hosted runner is attached to this environment, so `.github/workflows/deploy-local.yml` is **ready to enable** once a team laptop/server is registered as a self-hosted runner, and is gated on automatic `main` pushes by repository variable `SELF_HOSTED_DEPLOY_ENABLED=true` (so pushes do not hang in a pending runner queue prematurely).

### Setting Up the Self-Hosted Runner
1. On the target team machine (Windows/Linux/macOS with Docker & Docker Compose v2 running), open GitHub Repository **Settings → Actions → Runners → New self-hosted runner** and install/start the runner agent.
2. In GitHub Repository **Settings → Secrets and variables → Actions → Variables**, create:
   - `SELF_HOSTED_DEPLOY_ENABLED` = `true`
3. Trigger either via a merge/push to `main` or manually via **Actions → PayLink Local Deployment → Run workflow**.

### Health Checks
- **PayLink Backend (`http://localhost:8080/actuator/health`):** Configured via `spring-boot-starter-actuator` (`management.endpoint.health.show-details=always`) returning `HTTP 200` and `{"status":"UP","components":{"db":{"status":"UP"},"rabbit":{"status":"UP"},...}}`. Also wired into `docker-compose.yml` (`healthcheck` on `app`).
- **SQL Server (`paylink-sqlserver`):** Verified via `sqlcmd -Q 'SELECT 1'`.
- **RabbitMQ (`paylink-rabbitmq`):** Verified via `rabbitmq-diagnostics -q ping` (plus Management UI on `:15672`).
- **Mock Billers (`8091–8093`):** Each exposes `GET /health` returning `HTTP 200 OK`.

---

## 3. Rollback Procedure

If a new deployment on `main` fails its health check or introduces a regression in production/local Compose:

### Step 1: Identify the Previous Working Version
```bash
# Option A: Inspect local backup image tag and SHA recorded by deploy-local.yml
cat .deploy/previous_sha.txt
docker images paylink-backend

# Option B: Inspect recent merges/tags in Git
git log -n 10 --oneline main
```

### Step 2: Restore the Previous Application Version
- **Fast Container Rollback (No schema rollback needed):**
  ```bash
  # Re-tag the previous working image back to :local and recreate app container only
  docker tag paylink-backend:previous paylink-backend:local
  docker compose up -d --no-deps --no-build app
  ```
- **Full Source Checkout Rollback (Across code + compose + mock billers):**
  ```bash
  PREV_SHA=$(cat .deploy/previous_sha.txt)   # or commit SHA from git log
  git checkout "$PREV_SHA"
  docker compose up -d --build
  ```

### Step 3: Verify Restored Application Health
```bash
# Confirm container status and backend health endpoint
docker compose ps
curl -sf http://localhost:8080/actuator/health
```
Confirm `"status":"UP"` alongside `"db":{"status":"UP"}` and `"rabbit":{"status":"UP"}`, and optionally check `http://localhost:8080/swagger-ui/index.html` and `curl -sf http://localhost:8091/health`.

### Step 4: Database Migration Considerations & Limitations
- PayLink uses **Flyway** (`V1__initial_schema.sql`, `V2__reconciliation.sql`) with **additive migrations** and `spring.jpa.hibernate.ddl-auto=validate`.
- **Rollback Limitation:** Flyway Community does not support automated `flyway:undo` downgrades. Therefore:
  1. If a rollback restores an older `app` image that still matches all tables/columns already present in `V1`/`V2`, restore the container safely while leaving existing data intact.
  2. Never execute `DROP TABLE` or `docker compose down -v` during a live incident unless full SQL Server backups exist, because ledger entries (`ledger_entries`), payments (`payments`), and audit logs (`audit_records`) would be permanently lost.
  3. Always prefer **backward-compatible additive migrations** (nullable new columns before removal) and roll forward with a compensating migration (e.g., `V3__...sql`) if schema repair is required.
