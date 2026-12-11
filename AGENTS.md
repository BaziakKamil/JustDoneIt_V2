# JustDoneIt v2 – zasady pracy agenta

Aplikacja do zarządzania firmą wykończeniowo-budowlaną: projekty, główny etap (z możliwością rozbudowy na wiele etapów), przypisania/wolna pula, braki materiałowe, załączniki, komentarze, powiadomienia.

## Kontekst i język
- Budujemy backend w Spring Boocie (Kotlin, `/api/v1`) oraz klientów **Android, iOS i Web w Kotlin Multiplatform (KMP)** ze wspólnym modułem `shared` i współdzielonym UI w **Compose Multiplatform** (Jetpack Compose dla projektów multiplatformowych).
- Komunikacja w projekcie po polsku; nazwy techniczne, kod, API i modele po angielsku.

## Źródło prawdy: plan i API
- [just_done_it_plan_architektura.md](just_done_it_plan_architektura.md) opisuje plan zadań (sprinty: `BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`) oraz kontrakt API. Zawsze zacznij od niego.
- Gdy zadanie czegoś nie opisuje lub wymaga doprecyzowania, najpierw sprawdź ten plik i trzymaj się go.
- Jeśli plan nadal nie rozstrzyga kwestii, zapytaj użytkownika zamiast zgadywać; ustaloną decyzję zapisz w `AGENTS_LOG.md`.

## Stack, wersje i komendy (potwierdzone w BE-01)
- **Backend:** Kotlin `2.5.0`, JDK `25` (LTS), Spring Boot `4.2.0`, pakiet bazowy `pl.justdoneit`, PostgreSQL `17-alpine`, Flyway (`backend/src/main/resources/db/migration`), springdoc-openapi `3.2.1`, Testcontainers `2.0.5`.
- **Build:** wyłącznie Gradle `9.9.3` z Kotlin DSL (`build.gradle.kts`, `settings.gradle.kts`) i wersjami w `gradle/libs.versions.toml`; bez Groovy i bez Mavena (dotyczy backendu i wszystkich modułów KMP).
- **Komendy (katalog `backend/`):**
  - Baza lokalna: `cp .env.example .env && docker compose up -d` (`.env` jest w `.gitignore`)
  - Budowanie i testy: `./gradlew check`
  - Uruchomienie lokalne: `./gradlew bootRun`
- **Klienci (KMP + Compose Multiplatform):**
  - Osobny projekt Gradle w root repozytorium (`settings.gradle.kts` dla `:shared`, `:androidApp`, `:webApp`; `backend/` pozostaje niezależnym projektem Gradle).
  - Wspólny moduł `shared/` (Kotlin Multiplatform: Ktor client, `kotlinx.serialization`, Koin, `StateFlow`, `commonMain` / `expect`+`actual` / `commonTest`).
  - Targety UI w Compose Multiplatform: **Android** (`androidApp/`, `pl.justdoneit.android`, AGP `9.5.0`), **iOS** (`iosApp/`, `pl.justdoneit.ios`, natywny `Keychain` przez `actual`), **Web** (`webApp/`, `wasmJs`).

## Tryb nauki / Pair-Programming dla KMP (`KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`)
Użytkownik jest Android developerem i uczy się Kotlin Multiplatform od podstaw. Dla **wszystkich zadań KMP** (`Sprint 4–7`: `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`) obowiązuje **tryb mentora (strict hands-off)**:
- **Twarda zasada hands-off:** Agent **NIGDY** nie tworzy, nie edytuje ani nie usuwa plików w `shared/`, `androidApp/`, `iosApp/`, `webApp/` ani w rootowych plikach Gradle KMP (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`), i **nie robi commitów** za użytkownika w zadaniach KMP. Cały kod KMP pisze wyłącznie użytkownik.
- **Co robi agent:**
  - Na starcie każdej nowej rozmowy KMP najpierw czyta [KMP_PROGRESS.md](KMP_PROGRESS.md), [AGENTS_LOG.md](AGENTS_LOG.md) oraz skill `.agents/skills/justdoneit-kmp-mentor/SKILL.md`.
  - Prowadzi pracę w **mikrokrokach** (1 koncept / 1–2 pliki naraz): daje zwięzłą mini-lekcję (most **Android -> KMP**), konkretne zadanie, krótki przykład wzorca w konsoli (nie gotowca całego pliku) i komendę weryfikacji.
  - Gdy użytkownik napisze „sprawdź” (lub poprosi o review): uruchamia wyłącznie komendy **read-only** (`git status`, `git diff`, opcjonalnie `./gradlew` test/check), wypisuje konkretny feedback w konsoli (co jest dobrze, co i dlaczego poprawić z odniesieniem do pliku/linii) oraz zadaje **1 krótkie pytanie kontrolne**.
  - Po zaliczeniu mikrokroku aktualizuje checklistę w [KMP_PROGRESS.md](KMP_PROGRESS.md) (i wpis w [AGENTS_LOG.md](AGENTS_LOG.md) na koniec zadania `KMP-XX`/`AND-XX`/`IOS-XX`/`WEB-XX`).

## Granice pracy agenta
- **Zawsze:**
  - **Przed rozpoczęciem każdego zadania utwórz nowy branch z `main`** o nazwie `<nr-zadania>_<krotka_nazwa_snake_case>` (np. `be-05_projects_crud_and_visibility`, `kmp-01_shared_skeleton`) celujący docelowo do `main`. Nigdy nie implementuj nowego zadania bezpośrednio na `main`.
  - Pracuj wyłącznie nad jednym wskazanym zadaniem (`BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`) zgodnie z jego kryteriami akceptacji i (dla KMP) celem nauki.
  - Trzymaj reguły biznesowe w serwisach, a nie w kontrolerach; zwracaj DTO i błędy w formacie RFC 9457 `ProblemDetail`.
  - W KMP trzymaj logikę, modele, klienta sieciowego i stany (`StateFlow`) w `commonMain`, a kod platformowy ograniczaj do minimalnych implementacji `expect`/`actual` (np. magazyn tokenów).
  - Przestrzegaj reguły nieodwracalności stanu `CLOSED` (po ustawieniu `CLOSED` żadna operacja modyfikująca projekt, etap, przypisania, załączniki, braki czy komentarze nie może przejść).
  - Przy diagnozowaniu błędów czytaj tylko ostatnie istotne linie logów (nie zrzucaj całych długich plików logów do kontekstu).
- **Najpierw zapytaj:**
  - Przed dodaniem nowej zależności spoza ustalonego stacku.
  - Przed zmianą nazwy encji, pola w DTO, statusu lub ścieżki endpointu względem dokumentu architektury.
- **Nigdy:**
  - Nie zapisuj sekretów, haseł ani kluczy JWT w kodzie lub plikach konfiguracyjnych w repozytorium.
  - Nie implementuj funkcji oznaczonych jako „Poza zakresem MVP" (push FCM/APNs, offline sync, S3, wiele etapów w UI).
  - Nie przechodź samodzielnie do kolejnego zadania (`BE-XX`/`KMP-XX`/`AND-XX`/`IOS-XX`/`WEB-XX`) bez potwierdzenia zakończenia bieżącego.

## Struktura repozytorium
```
backend/     Spring Boot + Kotlin, src/{main,test}/kotlin (pl.justdoneit.{config,auth,user,project,materialrequest,attachment,comment,notification,shared})
             src/main/resources/db/migration  – migracje bazy
shared/      przyszły wspólny moduł KMP (commonMain, commonTest, androidMain, iosMain, wasmJsMain)
androidApp/  przyszły klient Android (Compose Multiplatform)
iosApp/      przyszły klient iOS (Compose Multiplatform + natywny Keychain)
webApp/      przyszły klient Web (KMP wasmJs + Compose Multiplatform)
```

## Architektura i granice warstw
- Warstwy: kontrolery/DTO -> serwisy domenowe/aplikacyjne -> repozytoria/infrastruktura.
- Brak logiki biznesowej i zapytań w kontrolerach.
- Encje bazodanowe i pola wrażliwe (np. `passwordHash`) nigdy nie wychodzą w odpowiedziach API – tylko DTO.

## Kluczowe reguły domeny i modelu
- **User**: `id`, `fullName`, `phone` (normalizowany), `specialization`, `role` (`ADMIN`, `SUPERVISOR`, `WORKER`), `isActive`.
- **Project**: przy tworzeniu `supervisorId` jest wymagany; w MVP powstaje 1 główny `Stage`, w strukturze przygotowanej pod wiele etapów.
- **Stany projektu**: `PLANNED`, `IN_PROGRESS`, `DELAYED`, `COMPLETED`, `CLOSED`.
  - `CLOSED` wymaga `closureReason` oraz `closedAt` / `closedById`.
  - Zamknięcie (`CLOSED`) tylko przez `ADMIN` lub przypisanego `SUPERVISOR`.
- **MaterialRequest** (brak materiałowy) to osobny byt od komentarzy (`ProjectComment`) i wysyła powiadomienie do przypisanego supervisora.

## Bezpieczeństwo na start
- Hasła hashowane przez BCrypt lub Argon2id (`PasswordEncoder`).
- Krótkotrwały `accessToken` + rotowany `refreshToken`, unieważniany przy wylogowaniu lub dezaktywacji konta.
- Rate limiting na logowaniu.
- Neutralny błąd 401 – bez zdradzania istnienia konta.
- Brak sekretów w repozytorium (konfiguracja przez zmienne środowiskowe).

## Jakość kodu
- Clean code, SOLID, DRY i ogólnie dobre praktyki; kod ma być czytelny zarówno dla człowieka, jak i agenta.
- Bez overengineeringu: nie dodawaj abstrakcji, warstw ani wzorców „na zapas" – dopiero przy realnej potrzebie (np. drugie użycie).
- Czytelne nazwy, małe funkcje i klasy z jedną odpowiedzialnością, brak martwego i zakomentowanego kodu, brak magic numbers.
- Trzymaj się najnowszych stabilnych wersji i idiomów (Java/Kotlin, Spring Boot, biblioteki). Wersje sprawdzaj przed użyciem, nie polegaj na pamięci.
- Testy dla logiki biznesowej i bezpieczeństwa; przed zakończeniem kroku uruchom build i testy.

## Rytm pracy z agentem
- Małe kroki, jedno zadanie naraz (`BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`).
- Bez zbędnych zależności i nadmiarowych abstrakcji.
- Po zakończeniu zadania użyj skilla `justdoneit-review` (tryb `task`: 2 niezależnych seniorów; na końcu każdego sprintu tryb `sprint`: AppSec/Pentest, modularyzacja/DAG i gotowość API pod KMP).
- Na koniec każdego kroku: **zwięzłe i czytelne podsumowanie** tego, co zrobiono — w formie krótkiej listy punktów (bez zbędnego lania wody), z listą zmienionych plików.

## Dziennik zmian: `AGENTS_LOG.md`
- Każdą zmianę w repozytorium zapisuj w [AGENTS_LOG.md](AGENTS_LOG.md): co zmieniono i w których plikach/katalogach. Ma to dawać agentowi szybki kontekst.
- Log jest jednocześnie dziennikiem postępu: każdy wpis jest podpisany identyfikatorem zadania (np. `BE-01`), datą i krótkim opisem wykonanej pracy.
- Wpisy w logu pisz zwięźle i czytelnie (konkrety bez ściany tekstu).
- **Log jest append-only**: dopisuj nowe wpisy na końcu pliku. Nigdy nie edytuj, nie usuwaj ani nie przepisuj wcześniejszych wpisów. Błąd w starym wpisie koryguj nowym wpisem odwołującym się do poprzedniego.
- Format wpisu:
  ```
  ## YYYY-MM-DD HH:MM – BE-XX – krótki tytuł
  - Co: opis zmiany
  - Gdzie: lista plików/katalogów
  ```
- Przeczytaj log na początku pracy, aby poznać aktualny stan projektu.
