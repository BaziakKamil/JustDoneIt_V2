# JustDoneIt v2

Construction and renovation company management application for field and office teams: projects, work stages, open task pool (`POOL`) and assignments, material shortage requests, attachments (PDF / photos), comments, and notifications.

## Architecture & Tech Stack

- **Backend (`backend/`)** — source of truth, business rules, security, and REST API (`/api/v1`):
  - Kotlin, JDK `25`, Spring Boot, PostgreSQL `17`, Flyway (`V1`–`V5`), springdoc-openapi, Testcontainers (exact versions in [backend/gradle/libs.versions.toml](backend/gradle/libs.versions.toml))
  - Gradle `9.9.3` (Kotlin DSL)
- **KMP + Compose Multiplatform Clients (`clients/`)** *(Sprint 4 complete; Sprint 5 next)*:
  - Exact versions managed in [clients/gradle/libs.versions.toml](clients/gradle/libs.versions.toml) (Kotlin Multiplatform, AGP, Compose Multiplatform, Ktor, Koin, Gradle `9.9.3`)
  - `clients/shared/` — shared KMP module + shared Compose Multiplatform UI (`pl.kamilbaziak.justdoneit`, Ktor client, `kotlinx.serialization`, Koin, `StateFlow`, `commonMain` / `expect`+`actual` / `commonTest`)
  - `clients/androidApp/` — Android entry point (`pl.kamilbaziak.justdoneit`)
  - `clients/iosApp/` — iOS entry point (`pl.kamilbaziak.justdoneit.JustDoneIt`, native `Keychain` via `actual`)
  - `clients/webApp/` — Web entry point (`wasmJs` + `js` targets via `webMain`)

> **Current status:** Backend (`BE-01`–`BE-12`, 35/35 `/api/v1` endpoints, 130 integration/unit tests — including Security & PII hardening and opt-in HttpOnly Web refresh cookie mode) and Sprint 4 shared KMP foundation (`KMP-01`–`KMP-03`: models, Ktor client, RFC 9457 error handling & `ApiErrorCodes`, `TokenStorage`, auth session & `Mutex` refresh rotation, domain APIs/repositories covering 35/35 endpoints, `Idempotency-Key` retry drafts, `ProjectPermissions`, `StateFlow` state holders, Koin DI modules, and 64 `commonTest` unit/integration tests) are implemented and verified. Sprint 5 (`AND-01`: Android Compose Multiplatform UI, `JustDoneItTheme`, and `AndroidTokenStorage`) is next.

## Repository Structure

```text
.
├── backend/              # Spring Boot (Kotlin), REST API /api/v1, Flyway migrations V1-V5, integration tests
├── clients/              # Independent Gradle project for KMP + Compose Multiplatform clients
│   ├── shared/           # Shared KMP module (models, networking, domain state, shared Compose UI)
│   ├── androidApp/       # Android application shell
│   ├── iosApp/           # iOS Xcode project & Swift entry point
│   └── webApp/           # Web application shell (wasmJs + js)
└── .github/              # GitHub Actions CI workflows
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

# Optional: run with realistic demo data seeded once (dev profile only)
SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun
```

> **Dev demo accounts (`SPRING_PROFILES_ACTIVE=dev` only):** password `JustDoneIt123!`
> - `k.baziak` (`ADMIN`), `m.kowalski` (`SUPERVISOR`), `t.nowak` (`WORKER`), `p.zielinski` (`WORKER`), `l.wojcik` (`WORKER`, no email/phone for recovery fallback testing), `d.mazur` (`WORKER`, `isActive = false` for blocked-login testing).

Once running:
- OpenAPI documentation (Swagger UI): `http://localhost:8080/swagger-ui.html` (controlled by `OPENAPI_ENABLED`)
- Healthcheck: `http://localhost:8080/actuator/health`

## Quick Start (KMP Clients)

See [clients/README.md](clients/README.md) for Android, iOS, and Web build/test commands (`cd clients && ./gradlew :shared:testAndroidHostTest`).

## License & Copyright

Copyright © 2026 Kamil Baziak. **All rights reserved.**

The code in this repository is made publicly visible for viewing purposes only. Copying, modifying, distributing, or using this code (in whole or in part, commercially or non-commercially) without prior written permission from the author is prohibited — see [LICENSE](LICENSE) for details.
