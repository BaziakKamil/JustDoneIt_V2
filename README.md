# JustDoneIt v2

Construction and renovation company management application for field and office teams: projects, work stages, open task pool (`POOL`) and assignments, material shortage requests, attachments (PDF / photos), comments, and notifications.

## Architecture & Tech Stack

- **Backend (`backend/`)** — source of truth, business rules, security, and REST API (`/api/v1`):
  - Kotlin `2.5.0`, JDK `25`, Spring Boot `4.2.0`
  - PostgreSQL `17`, Flyway, springdoc-openapi `3.2.1`, Testcontainers `2.0.5`
  - Gradle `9.9.3` (Kotlin DSL + `gradle/libs.versions.toml`)
- **KMP + Compose Multiplatform Clients *(planned)***:
  - `shared/` — shared Kotlin Multiplatform module (Ktor client, `kotlinx.serialization`, Koin, `StateFlow`, `commonMain` / `expect`+`actual` / `commonTest`)
  - `androidApp/` — Android client (Compose Multiplatform, AGP `9.5.0`)
  - `iosApp/` — iOS client (Compose Multiplatform + native `Keychain` via `actual`)
  - `webApp/` — Web client (`wasmJs` + Compose Multiplatform)

> **Current status:** Backend Sprints 1–3 (`BE-01`–`BE-10`: auth, users, projects, stages, pool/assignments, workflow, material requests, attachments, comments, and notifications) are implemented and verified. KMP clients (`shared/`, `androidApp/`, `iosApp/`, `webApp/`, Sprints 4–7) are next in the backlog.

## Repository Structure

```text
.
├── backend/       # Spring Boot (Kotlin), REST API /api/v1, Flyway migrations, integration tests
├── shared/        # Shared KMP module (planned: models, networking, state, domain rules)
├── androidApp/    # Android client (planned: Compose Multiplatform)
├── iosApp/        # iOS client (planned: Compose Multiplatform + Keychain)
├── webApp/        # Web client (planned: KMP wasmJs + Compose Multiplatform)
├── .github/       # GitHub Actions CI workflows
├── just_done_it_plan_architektura.md  # Task plan, data model, and API contract
├── AGENTS.md      # Engineering guidelines and repository conventions
└── AGENTS_LOG.md  # Append-only changelog and progress log
```

## User Roles

- **`ADMIN`** — full management of projects, team members, roles, and password resets.
- **`SUPERVISOR`** — oversight of assigned projects, worker assignments, stage tools, material shortage handling, and project status transitions (including irreversible `CLOSED`).
- **`WORKER`** — access to assigned projects and the open pool (`POOL`), self-claiming stages (`claim`), `start`/`complete` workflow, material shortage reporting, photos, and comments.

## Quick Start (Backend)

Prerequisites: JDK 25, Docker (for local PostgreSQL and Testcontainers).

```bash
cd backend

# 1. Local configuration (.env is gitignored)
cp .env.example .env

# 2. Start PostgreSQL 17
docker compose up -d

# 3. Build and run tests (requires Docker for Testcontainers)
./gradlew check

# 4. Load .env into shell and run the application locally
set -a && source .env && set +a
./gradlew bootRun
```

Once running:
- OpenAPI documentation (Swagger UI): `http://localhost:8080/swagger-ui/index.html` (controlled by `OPENAPI_ENABLED`)
- Healthcheck: `http://localhost:8080/actuator/health`

## Project Documentation

- [just_done_it_plan_architektura.md](just_done_it_plan_architektura.md) — full architecture, data model, permission matrix, `/api/v1` contract, and sprint backlog (`BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`).
- [AGENTS.md](AGENTS.md) — tech stack, code conventions, security rules, and branching workflow.
- [AGENTS_LOG.md](AGENTS_LOG.md) — chronological log of implemented changes.

## License & Copyright

Copyright © 2026 Kamil Baziak. **All rights reserved.**

The code in this repository is made publicly visible for viewing purposes only. Copying, modifying, distributing, or using this code (in whole or in part, commercially or non-commercially) without prior written permission from the author is prohibited — see [LICENSE](LICENSE) for details.
