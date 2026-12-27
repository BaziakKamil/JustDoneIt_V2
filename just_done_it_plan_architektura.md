# JustDoneIt v2 — Architektura, model danych, bezpieczeństwo, API i przepływ danych

## 1. Cel produktu i kontekst działania
Aplikacja wspierająca zarządzanie firmą wykończeniowo-budowlaną (prace wykończeniowe, płytki, regipsy, hydraulika, elektryka itd.) w terenie oraz na biurku. Zastępuje rozproszone notatniki, telefony i gubienie informacji o brakujących materiałach czy kolejnych etapach prac.

System opiera się na:
- **Backendzie w Spring Boocie (Kotlin)** (`/api/v1`) — jednym źródle prawdy, bazie danych, regułach biznesowych i bezpieczeństwie,
- **Wspólnym module Kotlin Multiplatform (`shared`)** współdzielącym modele, serializację, klienta sieciowego, reguły/stany i logikę aplikacji,
- **Klientach KMP:** **Android** (Jetpack Compose), **iOS** (Compose Multiplatform / SwiftUI) oraz **Web** (target webowy KMP / Compose Multiplatform).

### Role i hierarchia w firmie
- **ADMIN (szef):** pełny dostęp do zarządzania projektami, ludźmi, hasłami i ustawieniami; może też pełnić rolę supervisora lub pracownika przy konkretnych realizacjach.
- **SUPERVISOR (brygadzista / menedżer):** przypisywany przez admina do projektu (**wymagany** przy tworzeniu projektu; musi mieć rolę `SUPERVISOR` lub `ADMIN` i być aktywny). Dopisuje narzędzia/rzeczy do wzięcia na etapie, przydziela i odpina pracowników/etapy, odbiera powiadomienia o brakach materiałowych, aktualizuje ich status, odpowiada w wątku projektu, zarządza statusami (`DELAYED`, powrót z `COMPLETED` do `IN_PROGRESS`, `CLOSED`). Może też pracować jako wykonawca.
- **WORKER (pracownik):** widzi wyłącznie projekty, do których jest przypisany, oraz projekty z wolnej puli (`POOL`). Może pobrać wolny projekt/etap z puli, zaznacza start i koniec prac/etapu, opisuje wykonane prace, dodaje zdjęcia (`SITE_PHOTO`, `STAGE_PHOTO`), zgłasza braki materiałowe i pisze komentarze.

---

## 2. Założenia MVP, przejścia stanów, nauka KMP i zakres

### 2.1. Etapy i stany projektu
- **Jeden etap główny w MVP z gotowością na wiele etapów:** w pierwszej wersji każdy projekt ma domyślnie jeden główny etap (`Stage`), ale model danych i kontrakt API trzymają pojęcie etapu jako osobny byt (`stages`), aby w przyszłości łatwo dodać wiele etapów (np. wykucie, hydraulika, hydroizolacja, płytki, montaż) z osobnymi datami startu/końca, przypisaniami i zdjęciami. Pole `toolsToBring` należy wyłącznie do encji `Stage`.
- **Stany projektu (`ProjectStatus`) i reguły przejść:**
  - `PLANNED` — dodany, oczekuje na start.
  - `IN_PROGRESS` — w trakcie realizacji. Pierwsze wywołanie `start` na `Stage` zmienia etap na `IN_PROGRESS` oraz automatycznie przestawia projekt z `PLANNED` na `IN_PROGRESS`. Jeśli projekt był już w stanie `DELAYED`, etap przechodzi na `IN_PROGRESS`, ale projekt pozostaje w `DELAYED`.
  - `DELAYED` — opóźniony (przekroczony lub zagrożony termin; ustawiany ręcznie przez `SUPERVISOR` lub `ADMIN`).
  - `COMPLETED` — zakończony po stronie wykonawcy (prace wykonane, oczekuje na odbiór / potwierdzenie). Wywołanie `complete` na `Stage` zmienia etap na `COMPLETED`, a projekt przechodzi na `COMPLETED` **tylko wtedy, gdy wszystkie etapy projektu są w stanie `COMPLETED`**.
    - **Cofnięcie z `COMPLETED`:** tylko `ADMIN` lub przypisany `SUPERVISOR` może cofnąć projekt z `COMPLETED` do `IN_PROGRESS` (np. gdy przy odbiorze wykryto poprawki). Operacja ta automatycznie przestawia wskazany etap z `COMPLETED` z powrotem na `IN_PROGRESS` (czyści `completedAt` na etapie).
  - `CLOSED` — **stan końcowy i nieodwracalny** (tylko do odczytu); dostępny wyłącznie dla `ADMIN` lub przypisanego `SUPERVISOR`. Oznacza definitywne zamknięcie projektu (po odbiorze końcowym lub gdy projekt nie wypalił / klient się wycofał — **wymaga niepustego `closureReason`**, zapisuje `closedAt` i `closedById`). **Po przejściu projektu w `CLOSED` zablokowane są wszelkie modyfikacje** projektu, etapu, przypisań, załączników, braków materiałowych oraz dodawanie komentarzy (`409 Conflict`).

### 2.2. Definicje widoków listy projektów (`GET /api/v1/projects?view=...`)
- `ALL` — wszystkie projekty widoczne dla danego użytkownika (zgodnie z rolą).
- `ACTIVE` — projekty w toku: statusy `PLANNED`, `IN_PROGRESS` oraz `DELAYED`.
- `POOL` — wolna pula: projekty ze statusem `PLANNED` lub `IN_PROGRESS`, których główny etap ma **0 aktywnych przypisań** (gdzie aktywne przypisanie oznacza rekord `StageAssignment` z `finishedAt IS NULL`). Projekty ze statusem `DELAYED`, `COMPLETED` i `CLOSED` **nie należą** do `POOL`.
- `COMPLETED` — projekty ze statusem `COMPLETED` (gotowe do odbioru).
- `CLOSED` — projekty ze statusem `CLOSED` (archiwum / zamknięte).

### 2.3. Wolna pula (`claim`) i wieloosobowe przypisania
- **Pobranie z puli (`POST .../stages/{stageId}/claim`):**
  - Dostępne wyłącznie dla projektów spełniających definicję `POOL` (status `PLANNED` lub `IN_PROGRESS` oraz 0 aktywnych przypisań z `finishedAt IS NULL`).
  - Jeśli ten sam użytkownik ponowi żądanie (np. po retry sieciowym) i nadal jest jedynym przypisanym na tym etapie, backend zwraca `200 OK` z jego aktualnym przypisaniem (idempotentność dla ponowienia własnego żądania).
  - Jeśli etap ma już aktywne przypisanie innego użytkownika (np. inny pracownik wygrał wyścig o pulę albo etap został obsadzony przez supervisora), `claim` zwraca `409 Conflict`.
  - Wieloosobowe obsadzenie już rozpoczętego lub przypisanego etapu odbywa się wyłącznie przez `POST .../stages/{stageId}/assignments` (wykonywane przez `ADMIN` lub przypisanego `SUPERVISOR`), a nie przez `claim`.
- **Zmiana supervisora projektu:** zmiana `supervisorId` przez `PATCH /api/v1/projects/{projectId}` jest dozwolona wyłącznie dla `ADMIN`, zapisuje wpis w historii zmian projektu i wysyła powiadomienie `SUPERVISOR_CHANGED` do nowego (oraz poprzedniego) opiekuna.

### 2.4. Braki materiałowe, powiadomienia, teren, nauka KMP i zakres poza MVP
- **Braki materiałowe (`MaterialRequest`):** oddzielone od komentarzy (`ProjectComment`), aby nie ginęły w długich wątkach. Przy utworzeniu kopiują `targetSupervisorId = project.supervisorId` w chwili zgłoszenia; po ewentualnej zmianie supervisora projektu otwarte zgłoszenia (`OPEN`, `PREPARED`) pozostają widoczne dla bieżącego supervisora projektu.
- **Powiadomienia w MVP:** generowane wyłącznie dla zdarzeń `MATERIAL_REQUEST_CREATED`, `MATERIAL_REQUEST_STATUS_CHANGED`, `STAGE_ASSIGNED`, `PROJECT_CLOSED` oraz `SUPERVISOR_CHANGED`. **Komentarze (`ProjectComment`) oraz zmiana na `DELAYED` świadomie nie generują powiadomień w MVP.**
- **Praca w terenie i słaby zasięg:** w MVP nie budujemy silnika offline-first z lokalną bazą i synchronizacją konfliktów. Klienci zachowują dane formularza/zdjęcia przy błędzie sieci i oferują przycisk `Retry`, a dla `POST /material-requests` oraz `POST /comments` backend wspiera opcjonalny nagłówek `Idempotency-Key`.
- **Świadoma nauka z KMP (bez „vibecodowania”):** każde zadanie KMP ma wyraźny cel edukacyjny (np. granice `commonMain` vs `expect`/`actual`, `kotlinx.serialization`, obsługa błędów i odświeżania tokenów w Ktorze, współdzielony stan `StateFlow`, integracja z iOS oraz target webowy). Domyślnie obowiązuje tryb mentora (strict hands-off w `clients/` — zasady w `AGENTS.md`, `KMP_PROGRESS.md` i `.agents/skills/justdoneit-kmp-mentor/SKILL.md`), z możliwością delegowania wybranych kroków agentowi na wyraźne życzenie użytkownika.
- **Poza zakresem MVP:** powiadomienia push (FCM/APNs), pełny tryb offline z lokalną bazą i synchronizacją konfliktów, wiele równoległych/sekwencyjnych etapów w UI, generowanie miniatur obrazów po stronie serwera, eksport raportów PDF, zewnętrzny magazyn obiektowy S3.

---

## 3. Model danych MVP

### `User`
- `id` (UUID, generowany po stronie serwera)
- `fullName` (String)
- `phone` (String — normalizowany przez `libphonenumber` z domyślnym regionem `PL` / E.164, unikalny)
- `specialization` (String — np. „hydraulik”, „glazurnik / wykończenia”, „elektryk”, „brygadzista”)
- `role` (Enum: `ADMIN`, `SUPERVISOR`, `WORKER`)
- `passwordHash` (String — wyłącznie po stronie serwera, nigdy w DTO)
- `mustChangePassword` (Boolean — domyślnie `false`; ustawiane na `true` przy resecie hasła przez admina)
- `isActive` (Boolean)
- `tokenVersion` (Long — inkrementowane przy zmianie/resecie hasła, dezaktywacji lub degradacji roli; natychmiastowo unieważnia wcześniejsze JWT przez claim `tv`)
- `createdAt` (Instant)
- `updatedAt` (Instant)

### `RefreshToken`
- `id` (UUID)
- `userId` (UUID)
- `tokenHash` (String — SHA-256)
- `familyId` (UUID — rodzina tokenów do wykrywania ponownego użycia)
- `expiresAt` (Instant — TTL 30 dni)
- `revokedAt` (Instant?)
- `createdAt` (Instant)
- *Uwaga operacyjna:* cykliczne zadanie `@Scheduled` (raz na dobę) usuwa wygasłe/unieważnione tokeny starsze niż 7 dni po `expiresAt`.

### `IdempotencyRecord`
- `id` (UUID)
- `userId` (UUID)
- `idempotencyKey` (String — unikalny indeks na `(user_id, endpoint, idempotency_key)`)
- `endpoint` (String)
- `requestHash` (String — SHA-256 ciała żądania; powtórzenie klucza z innym ciałem zwraca `422 Unprocessable Entity` / `409 Conflict`)
- `responseStatus` (Int)
- `responseBody` (JSONB / Text)
- `expiresAt` (Instant — TTL 24 godziny)
- `createdAt` (Instant)

### `Project`
- `id` (UUID)
- `title` (String)
- `address` (String)
- `description` (String)
- `status` (Enum: `PLANNED`, `IN_PROGRESS`, `DELAYED`, `COMPLETED`, `CLOSED`)
- `closureReason` (String?, wymagane gdy `status == CLOSED`)
- `startDate` (LocalDate?)
- `plannedEndDate` (LocalDate?)
- `supervisorId` (UUID — wymagane przy tworzeniu; rola `SUPERVISOR` lub `ADMIN`, aktywny)
- `createdById` (UUID)
- `closedAt` (Instant?)
- `closedById` (UUID?)
- `version` (Long — `@Version`, blokada optymistyczna)
- `createdAt` (Instant)
- `updatedAt` (Instant)

### `ProjectStatusHistory` (audyt zmian statusu projektu)
- `id` (UUID)
- `projectId` (UUID)
- `fromStatus` (Enum: `ProjectStatus`?)
- `toStatus` (Enum: `ProjectStatus`)
- `changedById` (UUID)
- `reason` (String?)
- `createdAt` (Instant)

### `Stage`
- `id` (UUID)
- `projectId` (UUID)
- `title` (String)
- `description` (String?)
- `toolsToBring` (List<String>)
- `status` (Enum: `PENDING`, `IN_PROGRESS`, `COMPLETED`)
- `startedAt` (Instant?)
- `completedAt` (Instant?)
- `completionSummary` (String?)
- `sortOrder` (Int — w MVP `1`)
- `version` (Long — `@Version`, blokada optymistyczna)

### `StageAssignment`
- `id` (UUID — unikalny indeks na `(stage_id, user_id)`)
- `stageId` (UUID)
- `userId` (UUID)
- `assignedById` (UUID?)
- `assignmentSource` (Enum: `ASSIGNED`, `SELF_CLAIMED`)
- `startedAt` (Instant?)
- `finishedAt` (Instant? — `NULL` oznacza aktywne przypisanie)

### `Attachment`
- `id` (UUID)
- `projectId` (UUID)
- `stageId` (UUID?)
- `type` (Enum: `PLAN_PDF`, `SITE_PHOTO`, `STAGE_PHOTO`, `OTHER`)
- `fileName` (String — po sanityzacji)
- `mimeType` (String)
- `fileSizeBytes` (Long — max 15 MB)
- `storageKey` (String)
- `uploadedById` (UUID)
- `createdAt` (Instant)

### `MaterialRequest`
- `id` (UUID)
- `projectId` (UUID)
- `stageId` (UUID?)
- `requestedById` (UUID)
- `targetSupervisorId` (UUID)
- `itemName` (String)
- `quantityNote` (String?)
- `status` (Enum: `OPEN`, `PREPARED`, `RESOLVED`)
- `createdAt` (Instant)
- `resolvedAt` (Instant?)
- `resolvedById` (UUID?)

### `ProjectComment`
- `id` (UUID)
- `projectId` (UUID)
- `authorId` (UUID)
- `content` (String)
- `createdAt` (Instant)

### `Notification`
- `id` (UUID)
- `recipientUserId` (UUID)
- `type` (Enum: `MATERIAL_REQUEST_CREATED`, `MATERIAL_REQUEST_STATUS_CHANGED`, `STAGE_ASSIGNED`, `PROJECT_CLOSED`, `SUPERVISOR_CHANGED`)
- `title` (String)
- `body` (String)
- `projectId` (UUID?)
- `isRead` (Boolean)
- `readAt` (Instant?)
- `createdAt` (Instant)

---

## 4. Bezpieczeństwo, uwierzytelnianie i macierz dostępu

### 4.1. Hasła, tokeny i nagłówki bezpieczeństwa
- **Hasła i telefony:** hasła min. 10 znaków, haszowane przez `BCrypt` lub `Argon2id` (`PasswordEncoder`). Numery telefonów normalizowane po stronie serwera przez `libphonenumber` (region `PL`, E.164).
- **Reset i zmiana hasła:** `POST /api/v1/users/{userId}/reset-password` generuje bezpieczne losowe hasło tymczasowe (zwracane jednorazowo w odpowiedzi dla admina), ustawia `mustChangePassword = true`, inkrementuje `tokenVersion` oraz unieważnia wszystkie aktywne `RefreshToken` użytkownika. Przy logowaniu z `mustChangePassword = true` klient kieruje użytkownika do `POST /api/v1/auth/change-password`, które unieważnia pozostałe sesje i zwraca `200 OK` ze świeżą parą tokenów `TokenPairResponse`.
- **Format `accessToken` i `refreshToken`:**
  - `accessToken`: podpisany **JWT (`HS256` lub `RS256`)** z czasem życia **15 minut** (`sub = userId`, `role`, `tv = tokenVersion`, `iat`, `exp`). Filtr autoryzacji sprawdza stan aktywności użytkownika i `tokenVersion` (w lekkim cache Caffeine z krótkim TTL 30 s, inwalidowanym natychmiast po `COMMIT` przy zmianie stanu konta), dzięki czemu dezaktywacja, zmiana hasła lub degradacja roli odcina dostęp natychmiast.
  - `refreshToken`: losowy kryptograficznie token nieprzezroczysty (256-bit), zapisywany jako hash SHA-256 w tabeli `refresh_tokens` z **TTL 30 dni** i rotacją przy każdym `POST /api/v1/auth/refresh`. Ponowne użycie unieważnionego tokena z tej samej rodziny (`familyId`) unieważnia całą rodzinę.
- **Rate limiting:** 3-warstwowy limiter w pamięci (Caffeine, pojedyncza instancja MVP) na `/auth/login` (**5 prób / 15 min** per `IP + znormalizowany telefon`, **25 / 15 min** per `IP`, **15 / 15 min** per `telefon`) oraz throttling `/auth/change-password` (5/15 min per `userId`) i `/auth/refresh`, `/auth/logout` (60/min per `IP`), zwracający `429 Too Many Requests` z `Retry-After`. Neutralny błąd `401` przy złych danych.
- **HTTPS, CORS i nagłówki bezpieczeństwa:** produkcyjnie wymuszony HTTPS; konfiguracja CORS z białą listą domen klienta Web (bez `*` przy poświadczeniach); w Spring Security włączone nagłówki `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `Strict-Transport-Security`, `Referrer-Policy: no-referrer`, `Permissions-Policy` oraz bazowe `CSP`.
- **Przechowywanie tokenów na klientach KMP:** Android — `DataStore` + Android Keystore / Tink (unikamy przestarzałego `EncryptedSharedPreferences`); iOS — `Keychain` (przez warstwę natywną / `actual`); Web — bezpieczne mechanizmy sesji bez trzymania wrażliwych tokenów w `localStorage`.

### 4.2. Załączniki i przechowywanie plików
- **Dozwolone typy MIME (weryfikowane po zawartości / magic bytes, nie tylko po rozszerzeniu):**
  - `application/pdf` (tylko dla `type = PLAN_PDF`, upload wyłącznie `ADMIN` i przypisany `SUPERVISOR`),
  - `image/jpeg`, `image/png`, `image/webp` (dla `SITE_PHOTO`, `STAGE_PHOTO`, `OTHER`).
- **Limity rozmiaru i liczby:** max **15 MB** na pojedynczy plik oraz limit na projekt: max **50 plików** i **200 MB** łącznie (`409 ATTACHMENT_QUOTA_EXCEEDED`).
- **Zapis i usuwanie:** katalog lokalny definiowany przez zmienną środowiskową `STORAGE_ROOT_PATH` (domyślnie `./storage/attachments/{projectId}/{attachmentId}`), obsługiwany przez interfejs `FileStorageService`. Wywołanie `DELETE .../attachments/{attachmentId}` (zabronione, gdy projekt jest `CLOSED`) usuwa zarówno rekord w bazie, jak i plik fizyczny z dysku.

### 4.3. Macierz uprawnień (rola × zasób / endpoint)

| Obszar / Endpoint | `ADMIN` | `SUPERVISOR` | `WORKER` | Uwagi i kody `403` vs `404` |
|---|---|---|---|---|
| `POST /auth/login`, `/refresh`, `/logout` | Public / Sesja | Public / Sesja | Public / Sesja | Rate limit 5/15 min na `/login` |
| `POST /auth/change-password`, `GET /me` | Tak | Tak | Tak | Dotyczy własnego konta |
| `GET /users`, `GET /users/{id}` | Tak | Tak (tylko aktywni) | Nie (`403`) | Potrzebne supervisorowi do przydzielania ludzi |
| `POST /users`, `PATCH /users/{id}`, `POST /users/{id}/reset-password` | Tak | Nie (`403`) | Nie (`403`) | Zarządzanie kontami i rolami |
| `GET /projects` | Wszystkie | Swoje + `POOL` | Swoje + `POOL` | Filtr `view=ALL\|ACTIVE\|POOL\|COMPLETED\|CLOSED` |
| `POST /projects` | Tak | Tak | Nie (`403`) | Wymagany aktywny `supervisorId` (`SUPERVISOR`/`ADMIN`) |
| `GET /projects/{id}` | Wszystkie | Swoje + `POOL` | Swoje + `POOL` | Cudzy prywatny projekt -> `404 Not Found` |
| `PATCH /projects/{id}` (metadane) | Tak | Tak (swoje, bez zmiany `supervisorId`) | Nie (`403`) | Zmiana `supervisorId` tylko `ADMIN`; blokada po `CLOSED` |
| `PATCH /projects/{id}/status` (`DELAYED`, `CLOSED`, cofnięcie `COMPLETED -> IN_PROGRESS`) | Tak | Tak (swoje) | Nie (`403`) | Przy `CLOSED` wymagany `closureReason` |
| `PATCH /projects/{id}/stages/{stageId}` (`toolsToBring`, opis) | Tak | Tak (swoje) | Nie (`403`) | Blokada po `CLOSED` |
| `POST .../stages/{stageId}/claim` | Tak | Tak | Tak | Tylko projekty w `POOL`; `409` przy wyścigu |
| `POST` & `DELETE .../stages/{stageId}/assignments` | Tak | Tak (swoje) | Nie (`403`) | Przypisanie / odpięcie pracownika |
| `POST .../stages/{stageId}/start` & `/complete` | Tak | Tak (przypisany/opiekun) | Tak (przypisany) | Nieprzypisany worker -> `403` (lub `404` jeśli projekt niewidoczny) |
| `GET` & `POST .../material-requests` | Tak | Tak (swoje) | Tak (przypisany) | Obsługa `Idempotency-Key` przy `POST` |
| `PATCH .../material-requests/{id}/status` | Tak | Tak (swoje) | Nie (`403`) | Zmiana na `PREPARED` / `RESOLVED` |
| `POST .../attachments` (`PLAN_PDF`) | Tak | Tak (swoje) | Nie (`403`) | Max 15 MB, weryfikacja magic bytes |
| `POST .../attachments` (zdjęcia) | Tak | Tak (swoje) | Tak (przypisany) | Max 15 MB, weryfikacja magic bytes |
| `DELETE .../attachments/{id}` | Tak | Tak (swoje) | Tylko własne | Zabronione po `CLOSED` |
| `GET` & `POST .../comments` | Tak | Tak (swoje) | Tak (przypisany) | Obsługa `Idempotency-Key` przy `POST`; brak edycji/usuwania |
| `GET /notifications`, `POST .../read`, `/read-all` | Tak | Tak | Tak | Tylko własne powiadomienia |

---

## 5. Kontrakt REST API (`/api/v1`)
- **Format błędów:** **RFC 9457 (`ProblemDetail`)** z dodatkowymi polami `code` (np. `CLOSURE_REASON_REQUIRED`, `STAGE_ALREADY_CLAIMED`, `PROJECT_CLOSED`) oraz `fieldErrors`.
- **Paginacja:** parametry `page` (domyślnie `0`), `size` (domyślnie `20`, max `100`), `sort` (domyślnie `createdAt,desc`); odpowiedź zwraca `content`, `page`, `size`, `totalElements`, `totalPages`.
- **Czas i ID:** UUID generowane po stronie serwera; znaczniki zdarzeń jako `Instant` w UTC (ISO-8601), daty planowania jako `LocalDate`.

Pełna lista endpointów:
- **Auth:** `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `POST /api/v1/auth/change-password`
- **Users:** `GET /api/v1/me`, `GET /api/v1/users`, `GET /api/v1/users/{userId}`, `POST /api/v1/users`, `PATCH /api/v1/users/{userId}`, `POST /api/v1/users/{userId}/reset-password`
- **Projects:** `GET /api/v1/projects`, `POST /api/v1/projects`, `GET /api/v1/projects/{projectId}`, `PATCH /api/v1/projects/{projectId}`, `PATCH /api/v1/projects/{projectId}/status`
- **Stages & Assignments:** `PATCH /api/v1/projects/{projectId}/stages/{stageId}`, `POST /api/v1/projects/{projectId}/stages/{stageId}/claim`, `POST /api/v1/projects/{projectId}/stages/{stageId}/assignments`, `DELETE /api/v1/projects/{projectId}/stages/{stageId}/assignments/{userId}`, `POST /api/v1/projects/{projectId}/stages/{stageId}/start`, `POST /api/v1/projects/{projectId}/stages/{stageId}/complete`
- **Materials:** `GET /api/v1/projects/{projectId}/material-requests`, `POST /api/v1/projects/{projectId}/material-requests`, `PATCH /api/v1/projects/{projectId}/material-requests/{requestId}/status`
- **Attachments:** `GET /api/v1/projects/{projectId}/attachments`, `POST /api/v1/projects/{projectId}/attachments`, `GET /api/v1/projects/{projectId}/attachments/{attachmentId}/content`, `DELETE /api/v1/projects/{projectId}/attachments/{attachmentId}`
- **Comments:** `GET /api/v1/projects/{projectId}/comments`, `POST /api/v1/projects/{projectId}/comments`
- **Notifications:** `GET /api/v1/notifications` (zwraca `items` + `unreadCount`), `POST /api/v1/notifications/{notificationId}/read`, `POST /api/v1/notifications/read-all`

---

## 6. Architektura, infrastruktura i szkic struktury plików

### Architektura wysokiego poziomu i stack
- **Backend:** **Kotlin**, **Spring Boot**, pakiet bazowy `pl.justdoneit`, **PostgreSQL**, **Flyway**, `docker-compose.yml` dla lokalnego środowiska, `springdoc-openapi` (Swagger UI), testy integracyjne z **Testcontainers**, **GitHub Actions CI**.
- **Wspólny klient KMP (`shared`):** Ktor client, `kotlinx.serialization`, Koin, `StateFlow`, reguły domenowe i mapowanie błędów RFC 9457, współdzielone przez **Android**, **iOS** oraz **Web**.
- **Warstwy backendu:** `SecurityFilterChain` (JWT, aktywność konta, role, rate-limit, nagłówki bezpieczeństwa) -> `Controllers` (DTO, walidacja, mapowanie wyjątków na RFC 9457 `ProblemDetail`) -> `Services` (reguły biznesowe, transakcje, historia statusów) -> `Repositories` (SQL), `FileStorageService` oraz `NotificationService`.

### Podział migracji Flyway (`backend/src/main/resources/db/migration/`)
- `V1__init_users_and_auth.sql` — tabele `users`, `refresh_tokens` oraz `idempotency_records`.
- `V2__init_projects_stages_assignments.sql` — tabele `projects`, `project_status_history`, `stages`, `stage_tools` oraz `stage_assignments` (z unikalnym indeksem `(stage_id, user_id)`).
- `V3__add_users_token_version.sql` — kolumna `users.token_version` do natychmiastowej inwalidacji JWT.
- `V4__init_materials_attachments_comments_notifications.sql` — tabele `material_requests`, `attachments`, `project_comments` oraz `notifications`.

### Szkic katalogów (Backend + KMP `clients/`)
- **Backend (`backend/src/main/`):**
  - `resources/db/migration/V1..V4__*.sql`
  - `kotlin/pl/justdoneit/config/` (`SecurityConfig.kt`, `CorsProperties.kt`, `JsonBodySizeLimitFilter.kt`, `OpenApiConfig.kt`, `SchedulingConfig.kt`, `TimeConfig.kt`)
  - `kotlin/pl/justdoneit/auth/` (m.in. `LoginRateLimiter.kt`, `JwtService.kt`, `AuthService.kt`), `user/`, `project/`, `materialrequest/`, `attachment/` (m.in. `StorageProperties.kt`, `FileStorageService.kt`), `comment/`, `notification/`, `shared/`
- **Klienci KMP (`clients/` — osobny projekt Gradle, wersje w `clients/gradle/libs.versions.toml`):**
  - **Wspólny moduł (`clients/shared/src/`):**
    - `commonMain/kotlin/pl/kamilbaziak/justdoneit/model/` (modele, enumy `@Serializable`)
    - `commonMain/kotlin/pl/kamilbaziak/justdoneit/network/` (Ktor client, serializacja, RFC 9457 `ProblemDetail`, `ApiResult`, rotacja tokenów, `Idempotency-Key`)
    - `commonMain/kotlin/pl/kamilbaziak/justdoneit/domain/` (reguły widoczności/przejść, logika aplikacji / ViewModele oparte o `StateFlow`)
    - `commonMain/kotlin/pl/kamilbaziak/justdoneit/security/` (interfejs bezpiecznego magazynu tokenów `TokenStorage`)
    - `commonMain/kotlin/pl/kamilbaziak/justdoneit/` (współdzielone UI w Compose Multiplatform: `App.kt`, ekrany, komponenty)
    - `androidMain/`, `iosMain/`, `jsMain/`, `wasmJsMain/` (minimalne implementacje `expect`/`actual` per platforma)
    - `commonTest/` (testy jednostkowe modeli, mapowania błędów, auth i stanów)
  - **Android (`clients/androidApp/src/main/kotlin/pl/kamilbaziak/justdoneit/`):**
    - `MainActivity.kt` i lekka powłoka aplikacji Android (współdzielone UI żyje w `clients/shared`)
  - **iOS (`clients/iosApp/`):**
    - `iosApp/iOSApp.swift`, `ContentView.swift` (hostuje `MainViewController` z `:shared`), natywny bridge `Keychain`
  - **Web (`clients/webApp/src/webMain/`):**
    - punkt wejścia przeglądarkowy (`wasmJs` + `js`), zasoby `index.html` / `styles.css`, konfiguracja sesji w przeglądarce

---

## 7. Przepływ danych (kluczowe scenariusze)
1. **Logowanie i sesja:** `POST /auth/login` -> rate limit (5/15 min per `IP + znormalizowany telefon`) -> weryfikacja hasła (`PasswordEncoder`) i `isActive` -> wydanie JWT `accessToken` (15 min) + `refreshToken` (30 dni, `familyId`) -> zapis w bezpiecznym magazynie platformy (`actual` / Keychain / sesja web) -> wywołania Ktor z `Bearer` -> rotacja przez `POST /auth/refresh` przy wygaśnięciu.
2. **Utworzenie projektu i wejście ekipy:** `POST /projects` (z wymaganym `supervisorId`) tworzy `Project` (`PLANNED`), wpis w `ProjectStatusHistory` oraz główny `Stage` (`PENDING`) -> brak aktywnych przypisań kieruje projekt do `POOL` -> supervisor przypisuje/odpina ludzi (`assignments`) lub pracownik pobiera z puli (`claim`) -> `start` ustawia `startedAt` etapu i automatycznie przełącza projekt z `PLANNED` na `IN_PROGRESS`.
3. **Brak materiałowy i reakcja supervisora:** pracownik wysyła `POST .../material-requests` (`OPEN`, z `Idempotency-Key` wygenerowanym w `shared`) -> backend tworzy powiadomienie (`MATERIAL_REQUEST_CREATED`) dla `targetSupervisorId` -> supervisor zmienia status na `PREPARED` / `RESOLVED` (`PATCH .../status`, zapisując `resolvedById` i powiadomienie `MATERIAL_REQUEST_STATUS_CHANGED`) oraz dopisuje ustalenia w `POST .../comments`.
4. **Zakończenie i zamknięcie projektu:** wykonawca wywołuje `POST .../complete` (z opisem i opcjonalnymi zdjęciami `STAGE_PHOTO`), co ustawia `COMPLETED` na etapie i projekcie (gdy wszystkie etapy są ukończone) -> `ADMIN` lub przypisany `SUPERVISOR` potwierdza i ustawia `CLOSED` (z `closedAt`, `closedById`, wpisem w `ProjectStatusHistory` oraz wymaganym `closureReason`, blokując dalsze edycje) albo cofa do `IN_PROGRESS`.

---

## 8. Plan zadań (Pełny backlog Agile z KMP i celami nauki)

### Sprint 1 — Backend: Fundament, bezpieczeństwo, CI i użytkownicy
- **`BE-01`: Szkielet Spring Boot (Kotlin), baza PostgreSQL, Flyway `V1`, OpenAPI i GitHub Actions CI**
  - *Zakres:* inicjalizacja projektu Gradle w Kotlinie (`pl.justdoneit`, pluginy `kotlin-spring` i `kotlin-jpa`), `docker-compose.yml` z PostgreSQL, `springdoc-openapi`, pipeline CI uruchamiający testy, migracja `V1` (`users`, `refresh_tokens`, `idempotency_records`), encje i repozytoria.
  - *Kryteria akceptacji:* aplikacja startuje na czystej bazie, wykonuje `V1`, wystawia `/swagger-ui.html`, a CI przechodzi zielono.
- **`BE-02`: Uwierzytelnianie JWT + rotacja refresh tokenów i normalizacja telefonów**
  - *Zakres:* `SecurityFilterChain`, `PasswordEncoder` (`BCrypt`), normalizacja telefonów (`libphonenumber`, `PL`), `POST /auth/login`, `POST /auth/refresh` (z detekcją ponownego użycia `familyId`), `POST /auth/logout`, `POST /auth/change-password`.
  - *Kryteria akceptacji:* testy integracyjne (Testcontainers) potwierdzają logowanie, rotację tokena, unieważnienie całej rodziny przy ponownym użyciu starego tokena oraz blokadę nieaktywnego konta.
- **`BE-03`: RFC 9457 `ProblemDetail`, rate limiting logowania i nagłówki bezpieczeństwa**
  - *Zakres:* globalny handler wyjątków zwracający RFC 9457 (`code`, `fieldErrors`), rate limit 5 prób / 15 min per `IP + telefon` (Caffeine/Bucket4j), natychmiastowe unieważnianie sesji przy dezaktywacji użytkownika, nagłówki bezpieczeństwa HTTP i CORS.
  - *Kryteria akceptacji:* testy potwierdzają `429` po 5 błędnych próbach logowania, brak wycieku stacktrace'ów oraz format `ProblemDetail` dla błędów walidacji i uprawnień.
- **`BE-04`: Zarządzanie zespołem (`/me` i `/users`) oraz reset hasła przez admina**
  - *Zakres:* `GET /me`, `GET /users`, `GET /users/{userId}`, `POST /users`, `PATCH /users/{userId}`, `POST /users/{userId}/reset-password` (z `mustChangePassword = true`).
  - *Kryteria akceptacji:* testy integracyjne macierzy uprawnień potwierdzają dostęp `ADMIN`, ograniczony odczyt dla `SUPERVISOR` oraz `403` dla `WORKER`.

### Sprint 2 — Backend: Projekty, główny etap, pula (`POOL`) i przypisania
- **`BE-05`: Migracja `V2` i CRUD projektów z izolacją widoczności**
  - *Zakres:* migracja `V2` (`projects`, `project_status_history`, `stages`, `stage_assignments` z unikalnym indeksem `(stage_id, user_id)`), `GET /projects` z filtrami `view=ALL|ACTIVE|POOL|COMPLETED|CLOSED`, `POST /projects` (wymagany aktywny `supervisorId`, automatyczne tworzenie głównego `Stage`), `GET /projects/{id}`, `PATCH /projects/{id}` (zmiana `supervisorId` tylko dla `ADMIN`), `PATCH .../stages/{stageId}` (`toolsToBring`, opis).
  - *Kryteria akceptacji:* testy potwierdzają pełną izolację widoczności `WORKER` (`404` dla cudzych projektów), poprawne działanie filtrów `ACTIVE`/`POOL` oraz blokadę edycji w stanie `CLOSED`.
- **`BE-06`: Przypisania pracowników i wolna pula (`claim`)**
  - *Zakres:* `POST .../stages/{stageId}/claim` (transakcyjne pobranie z `POOL`, optymistyczne blokowanie `@Version`, idempotentne ponowienie dla tego samego usera), `POST .../stages/{stageId}/assignments` (wieloosobowe przypisanie przez `ADMIN`/`SUPERVISOR`), `DELETE .../stages/{stageId}/assignments/{userId}`.
  - *Kryteria akceptacji:* testy współbieżności potwierdzają `200` przy ponowieniu własnego `claim` oraz `409 Conflict` przy wyścigu dwóch pracowników o ten sam wolny projekt.
- **`BE-07`: Przebieg prac na etapie i maszyna stanów projektu**
  - *Zakres:* `POST .../stages/{stageId}/start` (ustawienie `startedAt`, przejście etapu i projektu z `PLANNED` na `IN_PROGRESS`), `POST .../stages/{stageId}/complete` (`completionSummary`, przejście na `COMPLETED`), `PATCH /projects/{id}/status` (`DELAYED`, cofnięcie `COMPLETED -> IN_PROGRESS`, nieodwracalne `CLOSED` z wymaganym `closureReason`, `closedAt`, `closedById` i audytem w `ProjectStatusHistory`).
  - *Kryteria akceptacji:* testy sprawdzają wszystkie dozwolone i zabronione przejścia stanów oraz pełną blokadę modyfikacji po ustawieniu `CLOSED`.

### Sprint 3 — Backend: Braki materiałowe, załączniki, komentarze i powiadomienia
- **`BE-08`: Migracja `V4` i braki materiałowe (`MaterialRequest`) z idempotentnością**
  - *Zakres:* migracja `V4` (`material_requests`, `attachments`, `project_comments`, `notifications`), `GET / POST .../material-requests` (obsługa nagłówka `Idempotency-Key`, kopiowanie `targetSupervisorId`), `PATCH .../material-requests/{id}/status` (`PREPARED`, `RESOLVED`, `resolvedById`) wraz z automatycznym tworzeniem powiadomień.
  - *Kryteria akceptacji:* testy potwierdzają brak duplikatów przy ponowieniu żądania z tym samym `Idempotency-Key`, `422/409` przy zmianie ciała dla tego samego klucza oraz generowanie powiadomienia dla supervisora.
- **`BE-09`: Załączniki (PDF i zdjęcia z budowy) z weryfikacją zawartości**
  - *Zakres:* `GET / POST / DELETE .../attachments` (`multipart/form-data`, limit 15 MB, weryfikacja magic bytes dla `application/pdf`, `image/jpeg`, `image/png`, `image/webp`, `PLAN_PDF` tylko dla `ADMIN`/`SUPERVISOR`), `GET .../attachments/{id}/content`, lokalny `FileStorageService`, dodanie `Content-Disposition` do `EXPOSED_CORS_HEADERS` w `SecurityConfig` (dla pobierania plików w kliencie Web `wasmJs`).
  - *Kryteria akceptacji:* testy odrzucają fałszywy plik `.exe` przemianowany na `.pdf`, przekroczenie limitu 15 MB oraz usuwanie po zamknięciu projektu (`CLOSED`).
- **`BE-10`: Komentarze na projekcie i system powiadomień w aplikacji**
  - *Zakres:* `GET / POST .../comments` (z obsługą `Idempotency-Key`, bez edycji i usuwania), `GET /notifications` (z `unreadCount`), `POST /notifications/{id}/read`, `POST /notifications/read-all`, harmonogram `@Scheduled` czyszczący wygasłe tokeny i klucze idempotencji.
  - *Kryteria akceptacji:* testy end-to-end obejmują pełny scenariusz budowy od utworzenia projektu, przez zgłoszenie braku worków na gruz i komentarz supervisora, po odbiór i zamknięcie.

### Sprint 4 — KMP (`shared`): Fundament wieloplatformowy, sieć, auth i reguły domenowe
> **Tryb pracy (Sprinty 4–7 — KMP Mentor / Pair-Programming):** Wszystkie zadania `KMP-XX`, `AND-XX`, `IOS-XX` i `WEB-XX` realizujemy wspólnie w trybie **nauczyciel–uczeń (strict hands-off)**: agent tłumaczy koncepty przez porównanie Android -> KMP, prowadzi w mikrokrokach i robi code review w konsoli, ale **nie edytuje kodu KMP** — cały kod pisze użytkownik. Szczegółowe rozbicie na mikrokroki i aktualny postęp znajdują się w [KMP_PROGRESS.md](KMP_PROGRESS.md), a zasady prowadzenia w `.agents/skills/justdoneit-kmp-mentor/SKILL.md`.

- **`KMP-01`: Szkielet KMP (`clients/shared` z targetami Android, iOS, Web `wasmJs` + `js`), Ktor i `kotlinx.serialization`**
  - *Zakres:* konfiguracja modułu `clients/shared` (`commonMain`, `androidMain`, `iosMain`, `jsMain`, `wasmJsMain`), wspólne modele/enumy, klient Ktor, parsowanie RFC 9457 `ProblemDetail` oraz interfejs `TokenStorage` z `expect`/`actual`. *Cel nauki:* zrozumienie granic `commonMain` vs `expect`/`actual` oraz serializacji bez refleksji.
  - *Kryteria akceptacji:* moduł `shared` kompiluje się dla wszystkich targetów i posiada testy jednostkowe modeli oraz mapowania błędów.
- **`KMP-02`: Wspólna obsługa sesji, rotacji `refreshToken`, logowania i zmiany hasła**
  - *Zakres:* wspólne repozytorium auth i logika odświeżania wygasłego `accessToken` (`POST /auth/refresh`) z bezpiecznym wylogowaniem przy odrzuceniu sesji, obsługa `mustChangePassword` oraz `/me`. *Cel nauki:* samodzielne przeanalizowanie wyścigu przy jednoczesnym odświeżaniu tokena przez kilka żądań.
  - *Kryteria akceptacji:* testy jednostkowe/integracyjne potwierdzają poprawne odświeżanie tokena i wyczyszczenie sesji po utracie ważności `refreshToken`.
- **`KMP-03`: Wspólne ViewModele / stany domenowe dla projektów, etapu, braków i powiadomień**
  - *Zakres:* współdzielone stany (`StateFlow`) i akcje dla list projektów (`ACTIVE`, `POOL`, `COMPLETED`, `CLOSED`), `claim`, `start`, `complete`, `MaterialRequest` oraz `ProjectComment` z generowaniem `Idempotency-Key` przy ponawianiu (`Retry`). *Cel nauki:* oddzielenie logiki stanów w `commonMain` od konkretnego frameworka UI.
  - *Kryteria akceptacji:* przepływy stanów są w pełni testowalne w `commonTest` bez uruchamiania emulatora lub przeglądarki.

### Sprint 5 — KMP Android (Jetpack Compose): Pełny klient terenowy i biurowy
- **`AND-01`: Integracja `shared` z Androidem, `AndroidTokenStorage` i logowanie / zmiana hasła**
  - *Zakres:* podłączenie `clients/shared` do aplikacji Android (`pl.kamilbaziak.justdoneit`), implementacja `actual` bezpiecznego magazynu tokenów (`DataStore` + Android Keystore / Tink), ekrany logowania, wymuszonej zmiany hasła oraz profilu `/me`.
  - *Kryteria akceptacji:* logowanie, automatyczne odświeżanie sesji i wymuszona zmiana hasła działają z lokalnym backendem.
- **`AND-02`: Lista projektów (`Aktywne`, `Wolna pula`, `Ukończone`), `claim`, powiadomienia i tworzenie projektu**
  - *Zakres:* nawigacja, lista projektów z filtrami i pulą, pobieranie z puli (`claim`), powiadomienia z licznikiem nieprzeczytanych, formularz tworzenia projektu i zarządzania zespołem dla ról uprawnionych.
  - *Kryteria akceptacji:* interfejs i dostępne akcje odpowiadają macierzy ról `ADMIN`, `SUPERVISOR` i `WORKER`.
- **`AND-03`: Szczegóły projektu, braki materiałowe, komentarze, załączniki i zamykanie (`CLOSED`)**
  - *Zakres:* widok szczegółów budowy, narzędzia (`toolsToBring`), przypisania, `start`/`complete`, braki materiałowe i komentarze z obsługą słabego zasięgu (`Retry` + `Idempotency-Key`), podgląd PDF i zdjęć, upload zdjęć oraz zmiana statusu / zamknięcie `CLOSED` z `closureReason`.
  - *Kryteria akceptacji:* projekt w stanie `CLOSED` jest w UI wyłącznie do odczytu, a błędy sieci nie gubią danych formularza.

### Sprint 6 — KMP iOS: Integracja wspólnego kodu i natywny styk z ekosystemem Apple
- **`IOS-01`: Konfiguracja targetu iOS w KMP, `KeychainTokenStore` i przepływ autoryzacji**
  - *Zakres:* podłączenie `clients/shared` do aplikacji iOS (`pl.kamilbaziak.justdoneit.JustDoneIt`), implementacja bezpiecznego zapisu tokenów w `Keychain`, obsługa logowania, wymuszonej zmiany hasła i odświeżania sesji. *Cel nauki:* zrozumienie, jak Kotlin/KMP łączy się z iOS i gdzie warto użyć natywnego mechanizmu Apple (`Keychain`).
  - *Kryteria akceptacji:* działające logowanie i utrzymanie sesji na symulatorze/urządzeniu iOS.
- **`IOS-02`: Ekrany projektów, wolnej puli (`claim`), powiadomień i szczegółów budowy**
  - *Zakres:* widoki list projektów (`Aktywne`, `Wolna pula`, `Ukończone`), szczegóły projektu i głównego etapu, przypisania, `start`/`complete`, tworzenie projektu (dla uprawnionych ról) oraz powiadomienia.
  - *Kryteria akceptacji:* spójność działania z Androidem i kontraktem `/api/v1`.
- **`IOS-03`: Braki materiałowe, komentarze, załączniki (PDF/zdjęcia) i zamykanie projektu (`CLOSED`)**
  - *Zakres:* zgłoszenia braków materiałowych i komentarze z obsługą `Retry` i `Idempotency-Key`, podgląd dokumentacji PDF i zdjęć, dodawanie zdjęć z aparatu/biblioteki oraz zamykanie projektu (`CLOSED` z powodem).
  - *Kryteria akceptacji:* pełny obieg pracy w terenie i odbioru projektu działa na iOS przeciwko wspólnemu backendowi.

### Sprint 7 — KMP Web: Panel biurowy w przeglądarce oparty o wspólny moduł KMP
- **`WEB-01`: Konfiguracja targetu webowego KMP (`wasmJs` + `js`), bezpieczna sesja i logowanie**
  - *Zakres:* uruchomienie targetu webowego (`wasmJs` + `js`) korzystającego ze wspólnego modułu `clients/shared`, bezpieczna obsługa sesji w przeglądarce (bez trzymania wrażliwych tokenów w `localStorage`), ekran logowania i zmiana hasła. *Cel nauki:* zrozumienie specyfiki uruchomienia KMP w przeglądarce (CORS, cykl życia sesji, ograniczenia środowiska webowego).
  - *Kryteria akceptacji:* aplikacja webowa uruchamia się w przeglądarce, loguje użytkownika i komunikuje się z `/api/v1`.
- **`WEB-02`: Widok biurowy projektów, zarządzanie zespołem i tworzenie budów**
  - *Zakres:* lista projektów (`Aktywne`, `Wolna pula`, `Do odbioru`, `Zamknięte`), tworzenie i edycja projektów/etapów, panel zarządzania użytkownikami i resetu haseł dla `ADMIN`.
  - *Kryteria akceptacji:* akcje i widoki respektują role `ADMIN`, `SUPERVISOR` i `WORKER`.
- **`WEB-03`: Szczegóły projektu, braki materiałowe, podgląd PDF/zdjęć i zamykanie projektu**
  - *Zakres:* obsługa braków materiałowych i komentarzy, podgląd planów PDF i zdjęć, powiadomienia oraz zmiana statusu / zamknięcie `CLOSED` z `closureReason` i blokadą dalszych zmian.
  - *Kryteria akceptacji:* panel biurowy pozwala nadzorować realizacje, braki i zamknięcia projektów w jednym spójnym ekosystemie KMP + Spring Boot.
