# AGENTS_LOG

Dziennik zmian i postępu. Tylko dopisywanie na końcu – wcześniejszych wpisów nie edytujemy (zasady w [AGENTS.md](AGENTS.md)).

## 2026-12-08 21:17 – SETUP – Szkielet repozytorium
- Co: utworzono szkielet katalogów backendu (pakiety `pl.justdoneit.*`, testy, `db/migration`), puste katalogi `android/` i `ios/`, `.gitignore` oraz `AGENTS.md` z zasadami pracy.
- Gdzie: `backend/src/main/java/pl/justdoneit/{config,auth,user,project,materialrequest,attachment,comment,notification,shared}`, `backend/src/test/java/pl/justdoneit/*`, `backend/src/main/resources/db/migration`, `android/`, `ios/`, `.gitignore`, `AGENTS.md`

## 2026-12-08 21:20 – SETUP – Zasady jakości kodu i dziennik zmian
- Co: do `AGENTS.md` dodano sekcję „Jakość kodu" (clean code, SOLID, DRY, bez overengineeringu, najnowsze standardy) oraz zasady prowadzenia append-only `AGENTS_LOG.md`; utworzono ten plik.
- Gdzie: `AGENTS.md`, `AGENTS_LOG.md`

## 2026-12-08 21:23 – SETUP – Plan i API jako źródło prawdy
- Co: do `AGENTS.md` dodano sekcję wskazującą `just_done_it_plan_architektura.md` jako miejsce planu zadań i kontraktu API; agent ma tam szukać doprecyzowań, a gdy ich brak – pytać użytkownika.
- Gdzie: `AGENTS.md`, `AGENTS_LOG.md`

## 2026-12-08 21:31 – SETUP – Stack, komendy i granice pracy agenta; Kotlin zamiast Javy
- Co: do `AGENTS.md` dodano sekcje „Stack, wersje i komendy" oraz „Granice pracy agenta" (Zawsze / Najpierw zapytaj / Nigdy). Zgodnie z zaktualizowanym planem (backend w Kotlinie) katalogi źródeł backendu zmieniono z `java/` na `kotlin/`, co koryguje wpis z 21:17 (tam użyto `java/`). Opis struktury w `AGENTS.md` dostosowano.
- Gdzie: `AGENTS.md`, `backend/src/main/kotlin/pl/justdoneit/*`, `backend/src/test/kotlin/pl/justdoneit/*`, `AGENTS_LOG.md`

## 2026-12-08 21:34 – SETUP – Gradle Kotlin DSL, wersje, czyszczenie planu
- Co: w `AGENTS.md` usunięto warianty Mavena, ustalono Gradle z Kotlin DSL i version catalog (backend i Android), dopisano orientacyjne wersje (Spring Boot 4.2.0, Kotlin 2.5.0, Gradle 9.9.3, AGP 9.5.0) do potwierdzenia w BE-01. W planie usunięto artefakty `[span_N]` i zmieniono „Gradle/Maven" w BE-01 na Gradle Kotlin DSL.
- Gdzie: `AGENTS.md`, `just_done_it_plan_architektura.md`, `AGENTS_LOG.md`

## 2026-12-08 22:05 – BE-01 – Szkielet Spring Boot (Kotlin), PostgreSQL, Flyway V1, OpenAPI i CI
- Co: zainicjalizowano projekt Gradle 9.9.3 (Kotlin DSL + `libs.versions.toml`) ze Spring Boot 4.2.0, Kotlin 2.5.0, JDK 25, springdoc-openapi 3.2.1 i Testcontainers 2.0.5; dodano `docker-compose.yml` (`postgres:17-alpine`) z `.env.example`, konfigurację `application.yml`, `OpenApiConfig`, migrację `V1__init_users_and_auth.sql` (`users`, `refresh_tokens`, `idempotency_records`), encje i repozytoria JPA, test integracyjny `ApplicationBootstrapIntegrationTest` (Testcontainers: Flyway V1, Swagger UI, Actuator, repozytoria) oraz workflow `.github/workflows/backend-ci.yml`. Zaktualizowano ostateczne wersje w `AGENTS.md`. Zweryfikowano `./gradlew check` (BUILD SUCCESSFUL) i uruchomienie kontenera `justdoneit-postgres` (Healthy).
- Gdzie: `backend/build.gradle.kts`, `backend/settings.gradle.kts`, `backend/gradle.properties`, `backend/gradle/libs.versions.toml`, `backend/gradlew*`, `backend/gradle/wrapper/*`, `backend/docker-compose.yml`, `backend/.env.example`, `backend/src/main/resources/application.yml`, `backend/src/main/resources/db/migration/V1__init_users_and_auth.sql`, `backend/src/main/kotlin/pl/justdoneit/JustDoneItApplication.kt`, `backend/src/main/kotlin/pl/justdoneit/config/OpenApiConfig.kt`, `backend/src/main/kotlin/pl/justdoneit/user/{UserRole,UserEntity,UserRepository}.kt`, `backend/src/main/kotlin/pl/justdoneit/auth/{RefreshTokenEntity,RefreshTokenRepository}.kt`, `backend/src/main/kotlin/pl/justdoneit/shared/{IdempotencyRecordEntity,IdempotencyRecordRepository}.kt`, `backend/src/test/kotlin/pl/justdoneit/ApplicationBootstrapIntegrationTest.kt`, `.github/workflows/backend-ci.yml`, `AGENTS.md`, `AGENTS_LOG.md`

## 2026-12-08 22:07 – BE-01 – Dodanie created_at/updated_at w users
- Co: na prośbę użytkownika dopisano kolumny `created_at` i `updated_at` w migracji `V1__init_users_and_auth.sql` oraz odpowiadające im pola z `@PreUpdate` w `UserEntity` przed commitem `BE-01`.
- Gdzie: `backend/src/main/resources/db/migration/V1__init_users_and_auth.sql`, `backend/src/main/kotlin/pl/justdoneit/user/UserEntity.kt`, `AGENTS_LOG.md`
