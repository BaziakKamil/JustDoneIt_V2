# JustDoneIt v2

Construction and renovation company management application for field and office teams: projects, work stages, open task pool (`POOL`) and assignments, material shortage requests, attachments (PDF / photos), comments, and notifications.

## Architecture & Tech Stack

- **Backend (`backend/`)** — source of truth, business rules, security, and REST API (`/api/v1`):
  - Kotlin, JDK `25`, Spring Boot, PostgreSQL `17`, Flyway (`V1`–`V4`), springdoc-openapi, Testcontainers (exact versions in [backend/gradle/libs.versions.toml](backend/gradle/libs.versions.toml))
  - Gradle `9.9.3` (Kotlin DSL)
- **KMP + Compose Multiplatform Clients (`clients/`)** *(in progress — Sprint 4)*:
  - Exact versions managed in [clients/gradle/libs.versions.toml](clients/gradle/libs.versions.toml) (Kotlin Multiplatform, AGP, Compose Multiplatform, Ktor, Koin, Gradle `9.9.3`)
  - `clients/shared/` — shared KMP module + shared Compose Multiplatform UI (`pl.kamilbaziak.justdoneit`, Ktor client, `kotlinx.serialization`, Koin, `StateFlow`, `commonMain` / `expect`+`actual` / `commonTest`)
  - `clients/androidApp/` — Android entry point (`pl.kamilbaziak.justdoneit`)
  - `clients/iosApp/` — iOS entry point (`pl.kamilbaziak.justdoneit.JustDoneIt`, native `Keychain` via `actual`)
  - `clients/webApp/` — Web entry point (`wasmJs` + `js` targets via `webMain`)

> **Current status:** Backend Sprints 1–3 (`BE-01`–`BE-10`: auth, users, projects, stages, pool/assignments, workflow, material requests, attachments, comments, and notifications) are implemented and verified (100/100 tests). In Sprint 4, `KMP-01` (shared KMP foundation, models, Ktor client, RFC 9457 error handling, `TokenStorage` `expect`/`actual`, and `commonTest`) is complete; `KMP-02` (auth session and token refresh) is next.

## Repository Structure

```text
.
├── backend/              # Spring Boot (Kotlin), REST API /api/v1, Flyway migrations V1-V4, integration tests
├── clients/              # Independent Gradle project for KMP + Compose Multiplatform clients
│   ├── shared/           # Shared KMP module (models, networking, domain state, shared Compose UI)
│   ├── androidApp/       # Android application shell
│   ├── iosApp/           # iOS Xcode project & Swift entry point
│   └── webApp/           # Web application shell (wasmJs + js)
├── .github/              # GitHub Actions CI workflows
├── just_done_it_plan_architektura.md  # Task plan, data model, and API contract
├── AGENTS.md             # Engineering guidelines and repository conventions
├── KMP_PROGRESS.md       # KMP sprint checklist and progress tracker
└── AGENTS_LOG.md         # Append-only changelog and progress log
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
- OpenAPI documentation (Swagger UI): `http://localhost:8080/swagger-ui.html` (controlled by `OPENAPI_ENABLED`)
- Healthcheck: `http://localhost:8080/actuator/health`

## Quick Start (KMP Clients)

See [clients/README.md](clients/README.md) for Android, iOS, and Web build/test commands (`cd clients && ./gradlew :shared:testAndroidHostTest`).

## Project Documentation

- [just_done_it_plan_architektura.md](just_done_it_plan_architektura.md) — full architecture, data model, permission matrix, `/api/v1` contract, and sprint backlog (`BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`).
- [AGENTS.md](AGENTS.md) — tech stack, code conventions, security rules, and branching workflow.
- [KMP_PROGRESS.md](KMP_PROGRESS.md) — Sprint 4–7 micro-step tracker for KMP clients.
- [AGENTS_LOG.md](AGENTS_LOG.md) — chronological log of implemented changes.

## License & Copyright

Copyright © 2026 Kamil Baziak. **All rights reserved.**

The code in this repository is made publicly visible for viewing purposes only. Copying, modifying, distributing, or using this code (in whole or in part, commercially or non-commercially) without prior written permission from the author is prohibited — see [LICENSE](LICENSE) for details.
