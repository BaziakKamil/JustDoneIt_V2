# JustDoneIt v2

Aplikacja do zarządzania firmą wykończeniowo-budowlaną w terenie i na biurku: projekty, etapy prac, wolna pula (`POOL`) i przypisania, braki materiałowe, załączniki (PDF / zdjęcia), komentarze oraz powiadomienia.

## Architektura i stack

- **Backend (`backend/`)** — źródło prawdy, reguły biznesowe, bezpieczeństwo i REST API (`/api/v1`):
  - Kotlin `2.5.0`, JDK `25`, Spring Boot `4.2.0`
  - PostgreSQL `17`, Flyway, springdoc-openapi `3.2.1`, Testcontainers `2.0.5`
  - Gradle `9.9.3` (Kotlin DSL + `gradle/libs.versions.toml`)
- **Klienci KMP + Compose Multiplatform**:
  - `shared/` — wspólny moduł Kotlin Multiplatform (Ktor client, `kotlinx.serialization`, Koin, `StateFlow`, `commonMain` / `expect`+`actual` / `commonTest`)
  - `androidApp/` — klient Android (Compose Multiplatform, AGP `9.5.0`)
  - `iosApp/` — klient iOS (Compose Multiplatform + natywny `Keychain` przez `actual`)
  - `webApp/` — klient Web (`wasmJs` + Compose Multiplatform)

## Struktura repozytorium

```text
.
├── backend/       # Spring Boot (Kotlin), REST API /api/v1, migracje Flyway, testy integracyjne
├── shared/        # Wspólny moduł KMP (modele, sieć, stany, reguły domenowe)
├── androidApp/    # Klient Android (Compose Multiplatform)
├── iosApp/        # Klient iOS (Compose Multiplatform + Keychain)
├── webApp/        # Klient Web (KMP wasmJs + Compose Multiplatform)
├── .github/       # Workflow GitHub Actions CI
├── just_done_it_plan_architektura.md  # Plan zadań, model danych i kontrakt API
├── AGENTS.md      # Zasady pracy i konwencje repozytorium
└── AGENTS_LOG.md  # Dziennik zmian i postępu (append-only)
```

## Role w systemie

- **`ADMIN`** — pełne zarządzanie projektami, zespołem, rolami i resetem haseł.
- **`SUPERVISOR`** — nadzór nad przypisanymi projektami, przypisania pracowników, narzędzia na etapie, obsługa braków materiałowych, zarządzanie statusami (w tym nieodwracalne `CLOSED`).
- **`WORKER`** — dostęp do własnych projektów i wolnej puli (`POOL`), podejmowanie prac (`claim`), `start`/`complete`, zgłaszanie braków materiałowych, zdjęcia i komentarze.

## Szybki start (Backend)

Wymagania: JDK 25, Docker (dla lokalnego PostgreSQL oraz Testcontainers).

```bash
cd backend

# 1. Konfiguracja lokalna (.env jest w .gitignore)
cp .env.example .env

# 2. Uruchomienie PostgreSQL 17
docker compose up -d

# 3. Budowanie i testy (wymaga Dockera dla Testcontainers)
./gradlew check

# 4. Uruchomienie aplikacji lokalnie
./gradlew bootRun
```

Po starcie aplikacji:
- Dokumentacja OpenAPI (Swagger UI): `http://localhost:8080/swagger-ui/index.html` (kontrolowana przez `OPENAPI_ENABLED`)
- Healthcheck: `http://localhost:8080/actuator/health`

## Dokumentacja projektu

- [just_done_it_plan_architektura.md](just_done_it_plan_architektura.md) — pełna architektura, model danych, macierz uprawnień, kontrakt `/api/v1` i backlog sprintów (`BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`).
- [AGENTS.md](AGENTS.md) — stack, konwencje kodu, reguły bezpieczeństwa i workflow branchowania.
- [AGENTS_LOG.md](AGENTS_LOG.md) — chronologiczny dziennik wdrożonych zmian.

## Licencja i prawa autorskie

Copyright © 2026 Kamil Baziak. **All rights reserved.**

Kod w tym repozytorium jest udostępniony publicznie wyłącznie do wglądu. Kopiowanie, modyfikowanie, dystrybucja oraz wykorzystywanie kodu (w całości lub w części, komercyjnie lub niekomercyjnie) bez uprzedniej pisemnej zgody autora jest zabronione — szczegóły w [LICENSE](LICENSE).
