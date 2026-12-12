# synthetic-ops-data-generator

A standalone Spring Boot 3.x (Java 21, Maven) CLI and REST microservice for generating realistic synthetic operational database records and time-aged filesystem fixtures for load testing, benchmarking, and retention-policy validation.

---

## Key Features

- **Configurable Batch DB Seeding**: Generates high-volume `user_sessions` and `audit_logs` records using JPA/Hibernate JDBC batching (`batch_size=500`, `SEQUENCE` allocation).
- **Time-Aged Filesystem Fixtures**: Creates realistic CSV/JSON transaction reports (10 KB – 250 KB), partial `.tmp` upload chunks, and valid `.zip` archive bundles with controlled `lastModifiedTime` timestamps.
- **Standalone Shared-DB Ready**: Works out of the box with embedded H2 (`AUTO_SERVER=TRUE`), or connects to PostgreSQL or an external H2 TCP server via Spring profiles or environment variables.
- **Multiple Execution Modes**:
  - **Auto-Run on Startup** (`CommandLineRunner`) with a formatted console summary table.
  - **REST Control & Live Stats API** (`POST /run`, `GET /stats`, `DELETE /reset`) with per-request JSON overrides.
  - **Optional Continuous Drip Mode** (`@Scheduled`) to trickle-feed new records and files on a configurable cron schedule.

---

## Data & Storage Schema

### Database Tables (`spring.jpa.hibernate.ddl-auto: update`)
1. **`user_sessions`**
   - `id` (`VARCHAR(36)` PK, UUID string)
   - `user_id` (`VARCHAR(64)`)
   - `token_hash` (`VARCHAR(128)`, SHA-256 hex)
   - `ip_address` (`VARCHAR(45)`)
   - `created_at` (`TIMESTAMP` / `Instant`)
   - `expires_at` (`TIMESTAMP` / `Instant`)
   - `status` (`VARCHAR(16)`: `ACTIVE`, `EXPIRED`, `REVOKED`)
2. **`audit_logs`**
   - `id` (`BIGINT` PK via `audit_logs_seq`, `allocationSize = 500`)
   - `actor` (`VARCHAR(100)`)
   - `action` (`VARCHAR(100)`)
   - `payload` (`TEXT` JSON payload)
   - `soft_deleted` (`BOOLEAN`)
   - `deleted_at` (`TIMESTAMP` / `Instant`, nullable)
   - `created_at` (`TIMESTAMP` / `Instant`)

### Local Storage Layout (`./storage` by default)
- **`./storage/incoming`**:
  - Transaction report files (`settlement_report_2026_*.csv`, `payout_batch_*.json`, 10 KB – 250 KB each)
  - Partial upload temp files (`upload_chunk_*.tmp`)
- **`./storage/archive`**:
  - Pre-built valid `.zip` archives (`settlement_archive_*.zip`)

---

## Default Simulation Profile

Every generation run creates a predictable split between **aged/stale** records and **active/fresh** records so downstream consumers or test suites can assert exact counts:

| Category | Default Volume | Aged / Stale Cohort | Active / Fresh Cohort |
| --- | --- | --- | --- |
| `user_sessions` | `5000` (batch size `500`) | `70%` (`expires_at` backdated 8–45 days ago) | `30%` (`expires_at` 1–7 days in future) |
| `audit_logs` | `3000` (batch size `500`) | `60%` (`soft_deleted=true`, `deleted_at` 31–90 days ago) | `20%` (`soft_deleted=true`, 1–15 days ago) + `20%` (`soft_deleted=false`) |
| Incoming Reports (`.csv`/`.json`) | `40` | `65%` (`lastModifiedTime` backdated 25–72 hours) | `35%` (current timestamp) |
| Incoming Temp (`.tmp`) | `15 + 5` | `15` (`lastModifiedTime` backdated 3–12 hours) | `5` (`lastModifiedTime` backdated 10 minutes) |
| Archive Bundles (`.zip`) | `10 + 5` | `10` (`lastModifiedTime` backdated 35–90 days) | `5` (`lastModifiedTime` backdated 5 days) |

---

## Running Locally

### 1. Default Shared H2 Auto-Server Mode (Out of the Box)
By default (`application.yml`), the service listens on port `8085` and uses:
```yaml
jdbc:h2:file:./data/opsdb;AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1
```
`AUTO_SERVER=TRUE` exposes an embedded H2 mixed-mode listener so any external tool or test runner can inspect or share the exact same database file concurrently.

```bash
mvn spring-boot:run
```

On startup (`generator.auto-run-on-startup=true`), the service seeds all tables and `./storage` directories and prints a summary table to the console.

### 2. PostgreSQL Mode
1. Create the target database in PostgreSQL:
   ```sql
   CREATE DATABASE opsdb;
   ```
2. Start `synthetic-ops-data-generator` with the `postgres` Spring profile:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=postgres
   ```
   Or override via environment variables:
   ```bash
   DB_URL=jdbc:postgresql://localhost:5432/opsdb \
   DB_USERNAME=postgres \
   DB_PASSWORD=postgres \
   DB_DRIVER=org.postgresql.Driver \
   mvn spring-boot:run
   ```

### 3. Standalone H2 TCP Server Mode
1. Start a standalone H2 TCP server:
   ```bash
   java -cp ~/.m2/repository/com/h2database/h2/<version>/h2-<version>.jar org.h2.tools.Server -tcp -tcpAllowOthers -tcpPort 9092 -ifNotExists
   ```
2. Start the generator with the `h2-tcp` profile:
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=h2-tcp
   ```
   (Connects to `jdbc:h2:tcp://localhost:9092/~/opsdb` as `sa` with an empty password.)

### 4. Continuous Drip Mode
Enable scheduled trickle-feed generation in `application.yml` or via CLI flags:
```bash
mvn spring-boot:run -Dspring-boot.run.arguments="--generator.drip-mode.enabled=true --generator.drip-mode.cron='0 */2 * * * *'"
```

### 5. Docker & Docker Compose (PostgreSQL + Generator)
Spin up PostgreSQL and `synthetic-ops-data-generator` together from the repository root:
```bash
docker compose up --build
```
This starts:
- `postgres` (`postgres:16-alpine`) on port `5432` with database `opsdb`
- `synthetic-ops-data-generator` on port `8085` with `./storage` mounted to `/app/storage`

Or build and run the standalone container against the embedded H2 database:
```bash
docker build -t synthetic-ops-data-generator .
docker run --rm -p 8085:8085 -v "$(pwd)/storage:/app/storage" synthetic-ops-data-generator
```

---

## REST API

Base URL: `http://localhost:8085/api/generator`

### 1. Inspect Live Inventory (`GET /stats`)
```bash
curl -s http://localhost:8085/api/generator/stats | jq
```
Queries the database and scans `./storage/incoming` & `./storage/archive` to report live counts broken down by stale/aged vs. active/fresh cohorts.

### 2. Trigger Generation with Custom Overrides (`POST /run`)
```bash
curl -s -X POST http://localhost:8085/api/generator/run \
  -H "Content-Type: application/json" \
  -d '{
    "sessionCount": 10000,
    "expiredSessionPercentage": 75,
    "auditLogCount": 5000,
    "staleSoftDeletedPercentage": 60,
    "incomingFileCount": 60,
    "staleIncomingPercentage": 70,
    "orphanTmpFileCount": 20,
    "freshTmpFileCount": 5,
    "oldArchiveZipCount": 12,
    "recentArchiveZipCount": 5
  }' | jq
```
Calling `POST /api/generator/run` with an empty body uses all defaults from `application.yml`.

### 3. Reset All Data & Storage (`DELETE /reset`)
```bash
curl -s -X DELETE http://localhost:8085/api/generator/reset | jq
```
Wipes `user_sessions`, `audit_logs`, and all files inside `./storage/incoming` and `./storage/archive`.
