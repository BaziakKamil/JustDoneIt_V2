# KMP Learning & Pair-Programming Progress (`JustDoneIt v2`)

> **Dla nowej instancji agenta (po resecie kontekstu):**
> 1. Przeczytaj ten plik, [AGENTS.md](AGENTS.md) oraz skill `.agents/skills/justdoneit-kmp-mentor/SKILL.md`.
> 2. **Domyślnie strict hands-off w `clients/`** — nie edytuj plików w `clients/` bez wyraźnego polecenia użytkownika (gdy użytkownik wprost deleguje krok agentowi, zrealizuj go, zweryfikuj testami i krótko opisz zmiany).
> 3. Znajdź pierwszy niezaznaczony `[ ]` mikrokrok poniżej i poprowadź użytkownika (mini-lekcja Android -> KMP, konkretne zadanie, mały przykład, review `git diff` w konsoli, 1 pytanie kontrolne).

**Status ogólny:**
- Backend MVP (`BE-01`–`BE-10`, Sprinty 1–3): **GOTOWY** (33 endpointy `/api/v1`, 100/100 testów, hardening security).
- Aktualny cel: **Sprint 4 -> `KMP-02` -> Mikrokrok 2.1** (`KMP-01` ukończone).

---

## Sprint 4 — KMP (`clients/shared/`): Fundament, sieć, auth i stany domenowe

### `KMP-01`: Szkielet KMP (`shared`), Ktor, `kotlinx.serialization` i `expect`/`actual`
*Branch docelowy:* `kmp-01_shared_skeleton_ktor_serialization`
- [x] **1.1. Projekt Gradle dla KMP w `clients/` (`clients/settings.gradle.kts`, `clients/build.gradle.kts`, `clients/gradle/libs.versions.toml`)** — konfiguracja oddzielnego projektu Gradle w `clients/` (równoległego do `backend/`) z modułem `:shared` i targetami Android (`com.android.kotlin.multiplatform.library`), `iosArm64`/`iosSimulatorArm64`, `wasmJs` + `js`.
- [x] **1.2. Konfiguracja `clients/shared/build.gradle.kts` i source sety** — zrozumienie hierarchii `commonMain`, `androidMain`, `iosMain`, `jsMain`, `wasmJsMain`, `commonTest` + dodanie Ktor, `kotlinx.serialization`, `kotlinx-coroutines`, Koin.
- [x] **1.3. Wspólne modele i enumy (`commonMain/.../model/`)** — `@Serializable` DTO i enumy zgodne z `/api/v1` (m.in. `UserRole`, `UserProfile`, `AuthTokens`, `AuthSessionResponse`, `ProjectStatus`, `StageStatus`, `PageResponse<T>`) bez `java.util.UUID` / `java.time.Instant`.
- [x] **1.4. `ProblemDetail` i mapowanie błędów RFC 9457 (`commonMain/.../network/`)** — parsowanie `code`, `detail`, `fieldErrors`, `Retry-After` oraz typowany wynik `ApiResult<T>` (`Success` / `Failure`).
- [x] **1.5. Pierwszy `expect`/`actual`: `TokenStorage` + konfiguracja klienta Ktor (`HttpClient`)** — interfejs magazynu tokenów, fabryka silnika Ktor per platforma (`OkHttp`/`Darwin`/`Js`) i pluginy `ContentNegotiation`, `HttpTimeout` + `DefaultRequest`.
- [x] **1.6. Testy w `commonTest`** — testy jednostkowe serializacji modeli, mapowania `ProblemDetail`, `TokenStorage` i mockowanego `HttpClient` (`ktor-client-mock`).

### `KMP-02`: Wspólna obsługa sesji, rotacji `refreshToken`, logowania i zmiany hasła
*Branch docelowy:* `kmp-02_auth_session_and_token_refresh`
- [ ] **2.1. `AuthApi` i `AuthRepository` (`login`, `refresh`, `logout`, `changePassword`, `getMe`)** — wywołania `/api/v1/auth/*` i `/api/v1/me` z zapisem tokenów w `TokenStorage`.
- [ ] **2.2. `SessionManager` i automatyczne odświeżanie tokena (Ktor `Auth` / `BearerTokens`)** — obsługa `401`, rotacja `refreshToken` i wylogowanie przy unieważnieniu sesji.
- [ ] **2.3. Wyścig współbieżnego odświeżania (`Mutex`)** — analiza problemu kilku równoległych requestów dostających `401` jednocześnie (pamiętając o detekcji ponownego użycia `familyId` na backendzie!).
- [ ] **2.4. Przepływ `mustChangePassword` i `SessionState` (`StateFlow`)** — stany `Loading`, `Unauthenticated`, `MustChangePassword`, `Authenticated(user)`.
- [ ] **2.5. Testy w `commonTest`** — testy rotacji tokena, wyścigu równoległych `401`, utraty sesji i `mustChangePassword`.

### `KMP-03`: Wspólne ViewModele / stany domenowe (`StateFlow`) i `Idempotency-Key`
*Branch docelowy:* `kmp-03_domain_state_and_idempotency`
- [ ] **3.1. `ProjectsApi` i `ProjectsRepository`** — listy projektów (`ACTIVE`, `POOL`, `COMPLETED`, `CLOSED`), szczegóły, `claim`, `start`, `complete`, zmiana statusu i `CLOSED`.
- [ ] **3.2. `MaterialsAndCommentsApi` + generator `Idempotency-Key`** — generowanie UUID w `commonMain` (`kotlin.uuid.Uuid`), zachowanie klucza przy `Retry` formularza.
- [ ] **3.3. `NotificationsApi` i `AttachmentsApi`** — lista powiadomień (`unreadCount`), `read`/`read-all`, lista/upload/usuwanie załączników.
- [ ] **3.4. Wspólne state holdery / ViewModele (`StateFlow`)** — `ProjectsListStateHolder`, `ProjectDetailsStateHolder`, `NotificationsStateHolder` + reguły uprawnień ról w UI (`ADMIN`/`SUPERVISOR`/`WORKER`, read-only dla `CLOSED`).
- [ ] **3.5. DI w Koin (`commonMain`) i testy w `commonTest`** — konfiguracja modułów Koin i testy przepływów stanów bez emulatora.

---

## Sprint 5 — KMP Android (`clients/androidApp/`, Compose Multiplatform)

### `AND-01`: Integracja `shared`, `AndroidTokenStorage` i logowanie / zmiana hasła
*Branch docelowy:* `and-01_android_app_auth_and_storage`
- [ ] **4.1. Szkielet `androidApp/` + podłączenie `:shared` i Koin** — `MainActivity`, konfiguracja Gradle (wersje z `clients/gradle/libs.versions.toml`, Compose Multiplatform), `baseUrl` do lokalnego backendu (`10.0.2.2:8080`), oraz posprzątanie plików startowych z wizarda (`Greeting.kt`, `GreetingUtil.kt`, `Platform.kt`).
- [ ] **4.2. `AndroidTokenStorage` (`DataStore` + Android Keystore / Tink)** — implementacja bezpiecznego zapisu `accessToken`/`refreshToken` na Androidzie (zastępująca domyślny `InMemoryTokenStorage` w `androidMain`).
- [ ] **4.3. Ekrany: Login, Wymuszona zmiana hasła (`mustChangePassword`) i Profil (`/me`)** — nawigacja oparta o `SessionState` z `shared`.

### `AND-02`: Lista projektów (`ACTIVE`/`POOL`/`COMPLETED`), `claim`, powiadomienia i tworzenie projektu
*Branch docelowy:* `and-02_projects_list_pool_and_notifications`
- [ ] **5.1. Nawigacja główna + lista projektów z zakładkami (`Aktywne`, `Wolna pula`, `Ukończone`, `Zamknięte`)** — wyszukiwarka, pull-to-refresh, obsługa błędów.
- [ ] **5.2. Akcja `claim` z wolnej puli + obsługa `409 Conflict`**.
- [ ] **5.3. Ekran powiadomień (`unreadCount`, `read`, `read-all`) oraz formularz tworzenia projektu i panel użytkowników (`ADMIN`/`SUPERVISOR`)**.

### `AND-03`: Szczegóły projektu, braki materiałowe, komentarze, załączniki i `CLOSED`
*Branch docelowy:* `and-03_project_details_attachments_and_close`
- [ ] **6.1. Ekran szczegółów projektu i głównego etapu** — `toolsToBring`, przypisania, `start`/`complete`, tryb read-only dla `CLOSED`.
- [ ] **6.2. Braki materiałowe i komentarze z `Retry` + `Idempotency-Key`** — zachowanie stanu formularza przy braku zasięgu.
- [ ] **6.3. Załączniki (upload zdjęć, podgląd PDF/zdjęć, usuwanie) oraz zamykanie projektu (`CLOSED` z `closureReason`)**.

---

## Sprint 6 — KMP iOS (`clients/iosApp/`, Compose Multiplatform + natywny `Keychain`)

### `IOS-01`: Konfiguracja targetu iOS, `KeychainTokenStore` i logowanie
*Branch docelowy:* `ios-01_ios_target_keychain_and_auth`
- [ ] **7.1. Konfiguracja `iosApp/` (Xcode + framework z `:shared`) i uruchomienie Compose Multiplatform na symulatorze iOS**.
- [ ] **7.2. Natywny `KeychainTokenStore`** — bezpieczny zapis tokenów w Apple Keychain (bridge `actual` / Swift).
- [ ] **7.3. Przepływ logowania, odświeżania sesji i `mustChangePassword` na iOS**.

### `IOS-02`: Współdzielone ekrany projektów, `POOL`/`claim`, powiadomień i szczegółów
*Branch docelowy:* `ios-02_ios_projects_and_notifications`
- [ ] **8.1. Podpięcie współdzielonego UI Compose Multiplatform (lista projektów, `claim`, powiadomienia, tworzenie projektu)**.
- [ ] **8.2. Weryfikacja nawigacji, bezpiecznych obszarów (`safeArea`) i spójności z Androidem**.

### `IOS-03`: Braki materiałowe, komentarze, załączniki (aparat/galeria/PDF) i `CLOSED`
*Branch docelowy:* `ios-03_ios_attachments_and_closure`
- [ ] **9.1. Integracja natywnego wyboru zdjęć / podglądu PDF na iOS (bridge z UI w Compose Multiplatform)**.
- [ ] **9.2. Pełny obieg E2E na symulatorze iOS przeciwko lokalnemu backendowi**.

---

## Sprint 7 — KMP Web (`clients/webApp/`, `wasmJs` + `js` + Compose Multiplatform)

### `WEB-01`: Konfiguracja targetu `wasmJs`, bezpieczna sesja w przeglądarce i logowanie
*Branch docelowy:* `web-01_web_wasmjs_auth_and_session`
- [ ] **10.1. Szkielet `webApp/` (`wasmJs` + Compose Multiplatform) i uruchomienie w przeglądarce przeciwko backendowi (CORS)**.
- [ ] **10.2. Bezpieczna obsługa sesji w przeglądarce** — brak tokenów w `localStorage` (decyzja: in-memory + opcjonalny tryb `HttpOnly` cookie/CSRF na backendzie).
- [ ] **10.3. Ekran logowania i wymuszonej zmiany hasła w przeglądarce**.

### `WEB-02`: Panel biurowy projektów, zarządzanie zespołem i tworzenie budów
*Branch docelowy:* `web-02_web_projects_and_team_management`
- [ ] **11.1. Responsywny layout biurowy dla listy projektów i tworzenia/edycji budów**.
- [ ] **11.2. Panel zarządzania użytkownikami i resetu haseł dla `ADMIN`**.

### `WEB-03`: Szczegóły projektu, braki materiałowe, podgląd/pobieranie PDF i `CLOSED`
*Branch docelowy:* `web-03_web_details_attachments_and_closure`
- [ ] **12.1. Braki materiałowe, komentarze, powiadomienia i zamykanie projektu (`CLOSED` z `closureReason`)**.
- [ ] **12.2. Pobieranie/podgląd załączników (wykorzystanie `Content-Disposition` w CORS) i końcowy test E2E wszystkich 3 klientów**.
