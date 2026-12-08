# JustDoneIt v2 – zasady pracy agenta

Aplikacja do zarządzania firmą wykończeniowo-budowlaną: projekty, główny etap (z możliwością rozbudowy na wiele etapów), przypisania/wolna pula, braki materiałowe, załączniki, komentarze, powiadomienia.

## Kontekst i język
- Budujemy backend w Spring Boocie (`/api/v1`) dla klientów: Android (Jetpack Compose), iOS i Web.
- Komunikacja w projekcie po polsku; nazwy techniczne, kod, API i modele po angielsku.

## Źródło prawdy: plan i API
- [just_done_it_plan_architektura.md](just_done_it_plan_architektura.md) opisuje plan zadań (sprinty, BE-XX) oraz kontrakt API. Zawsze zacznij od niego.
- Gdy zadanie czegoś nie opisuje lub wymaga doprecyzowania, najpierw sprawdź ten plik i trzymaj się go.
- Jeśli plan nadal nie rozstrzyga kwestii, zapytaj użytkownika zamiast zgadywać; ustaloną decyzję zapisz w `AGENTS_LOG.md`.

## Stack, wersje i komendy (aktualizowane po BE-01)
- **Backend:** Kotlin, Spring Boot, pakiet bazowy `pl.justdoneit`, PostgreSQL, Flyway (`backend/src/main/resources/db/migration`), springdoc-openapi, Testcontainers.
- **Build:** wyłącznie Gradle z Kotlin DSL (`build.gradle.kts`, `settings.gradle.kts`) i wersjami w `gradle/libs.versions.toml`; bez Groovy i bez Mavena (dotyczy backendu i Androida).
- **Wersje (orientacyjne, z wyszukiwania z 2026-12-08):** Spring Boot 4.2.0, Kotlin 2.5.0, Gradle 9.9.3, Android Gradle Plugin 9.5.0. Zawsze używaj najnowszych stabilnych, sprawdzonych wersji (bez RC/milestone/snapshot); w BE-01 potwierdź je w oficjalnych źródłach (start.spring.io, gradle.org, kotlinlang.org) i wpisz tu ostateczne. PostgreSQL: najnowszy stabilny major w obrazie Docker, bez świeżych wydań `.0`, ustalany w BE-01.
- **Komendy (katalog `backend/`):**
  - Baza lokalna: `docker compose up -d`
  - Budowanie i testy: `./gradlew check`
  - Uruchomienie lokalne: `./gradlew bootRun`
- **Klienci:** Android (`pl.justdoneit.android`, Kotlin + Jetpack Compose, Gradle Kotlin DSL), iOS (`pl.justdoneit.ios`, SwiftUI).

## Granice pracy agenta
- **Zawsze:**
  - Pracuj wyłącznie nad jednym wskazanym zadaniem (`BE-01`, `BE-02` itd.) zgodnie z jego kryteriami akceptacji.
  - Trzymaj reguły biznesowe w serwisach, a nie w kontrolerach; zwracaj DTO i błędy w formacie RFC 9457 `ProblemDetail`.
  - Przestrzegaj reguły nieodwracalności stanu `CLOSED` (po ustawieniu `CLOSED` żadna operacja modyfikująca projekt, etap, przypisania, załączniki, braki czy komentarze nie może przejść).
  - Przy diagnozowaniu błędów czytaj tylko ostatnie istotne linie logów (nie zrzucaj całych długich plików logów do kontekstu).
- **Najpierw zapytaj:**
  - Przed dodaniem nowej zależności spoza ustalonego stacku.
  - Przed zmianą nazwy encji, pola w DTO, statusu lub ścieżki endpointu względem dokumentu architektury.
- **Nigdy:**
  - Nie zapisuj sekretów, haseł ani kluczy JWT w kodzie lub plikach konfiguracyjnych w repozytorium.
  - Nie implementuj funkcji oznaczonych jako „Poza zakresem MVP" (push FCM/APNs, offline sync, S3, wiele etapów w UI).
  - Nie przechodź samodzielnie do kolejnego zadania `BE-XX` bez potwierdzenia zakończenia bieżącego.

## Struktura repozytorium
```
backend/   Spring Boot + Kotlin, src/{main,test}/kotlin (pl.justdoneit.{config,auth,user,project,materialrequest,attachment,comment,notification,shared})
           src/main/resources/db/migration  – migracje bazy
android/   przyszły klient Android (Jetpack Compose)
ios/       przyszły klient iOS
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
- Małe kroki, jedno zadanie naraz (BE-01, BE-02 itd.).
- Bez zbędnych zależności i nadmiarowych abstrakcji.
- Na koniec każdego kroku: krótkie podsumowanie zmian i lista plików.

## Dziennik zmian: `AGENTS_LOG.md`
- Każdą zmianę w repozytorium zapisuj w [AGENTS_LOG.md](AGENTS_LOG.md): co zmieniono i w których plikach/katalogach. Ma to dawać agentowi szybki kontekst.
- Log jest jednocześnie dziennikiem postępu: każdy wpis jest podpisany identyfikatorem zadania (np. `BE-01`), datą i krótkim opisem wykonanej pracy.
- **Log jest append-only**: dopisuj nowe wpisy na końcu pliku. Nigdy nie edytuj, nie usuwaj ani nie przepisuj wcześniejszych wpisów. Błąd w starym wpisie koryguj nowym wpisem odwołującym się do poprzedniego.
- Format wpisu:
  ```
  ## YYYY-MM-DD HH:MM – BE-XX – krótki tytuł
  - Co: opis zmiany
  - Gdzie: lista plików/katalogów
  ```
- Przeczytaj log na początku pracy, aby poznać aktualny stan projektu.
