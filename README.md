# ops-automation-suite

A multi-service **Spring Boot 3 (Java 21)** monorepo designed around clean microservice boundaries, shared infrastructure contracts, and automated Git/CI workflows.

---

## Services

| Service | Port | Purpose | Docs |
| --- | --- | --- | --- |
| [`synthetic-ops-data-generator`](./synthetic-ops-data-generator) | `8085` | Standalone CLI & REST microservice for batch-seeding synthetic operational database records (`user_sessions`, `audit_logs`) and time-aged filesystem fixtures (`./storage/incoming`, `./storage/archive`) | [Service README](./synthetic-ops-data-generator/README.md) |

---

## Architecture Highlights

- **Independent Deployables, Shared Contract**: Each microservice maintains its own `pom.xml`, `Dockerfile`, configuration, and lifecycle while sharing PostgreSQL/H2 schemas and mounted storage directories.
- **High-Throughput JDBC Batching**: Uses JPA `GenerationType.SEQUENCE` (`allocationSize = 500`), `Persistable<String>`, and Hibernate `batch_size = 500` to insert thousands of synthetic records in milliseconds.
- **Container-Ready**: Multi-stage Alpine JRE 21 Docker builds + root `docker-compose.yml` for one-command local orchestration with PostgreSQL 16.
- **Automated Quality Gates**: GitHub Actions CI (`build-and-test`) validates compilation, tests, and JAR packaging on every push and pull request.

---

## Quickstart

### Run Everything with Docker Compose
```bash
docker compose up --build
```
Starts PostgreSQL 16 (`opsdb`) and `synthetic-ops-data-generator` on `http://localhost:8085`.

### Run Locally with Maven
```bash
cd synthetic-ops-data-generator
mvn spring-boot:run
```

---

## Git & Branching Workflow

This repository follows a structured single-maintainer workflow:
- **`main`**: Protected release branch (PR + passing CI required; force-push and deletion disabled).
- **`develop`**: Protected integration branch (PR + passing CI required; force-push and deletion disabled).
- **`feat/*`, `bugFix/*`, `chore/*`, `docs/*`**: Short-lived working branches merged into `develop` via Pull Requests using Conventional Commits.

See [CONTRIBUTING.md](./CONTRIBUTING.md) for commit and PR conventions.
