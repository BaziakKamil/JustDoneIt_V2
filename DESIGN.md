# JustDoneIt v2 — Design System & Multi-Platform UI Specification

> **Zakres:** Wspólny system projektowy dla **Android (Material 3)**, **iOS (natywne wzorce HIG)** oraz **Web (panel biurowy `wasmJs`/`js`)** budowanych w **Kotlin Multiplatform + Compose Multiplatform** (`clients/shared/`).
> **Kontrakt API:** 33 endpointy `/api/v1` opisane w [just_done_it_plan_architektura.md](just_done_it_plan_architektura.md).

---

## 1. Kierunek wizualny: *Terenowo-Techniczny („Dziennik Budowy”)*

JustDoneIt to narzędzie operacyjne używane w dwóch skrajnie różnych środowiskach:
1. **Na budowie (Android / iOS):** ostre słońce albo ciemne pomieszczenie w stanie surowym, zakurzone dłonie lub rękawice robocze, słaby zasięg LTE/5G, obsługa jedną ręką w biegu.
2. **W biurze (Web):** jednoczesny nadzór nad wieloma budowami, szybkie przydzielanie ekip, reagowanie na braki materiałowe, podgląd planów PDF i zarządzanie kontami zespołu.

### Cztery filary wizualne
1. **Paleta wysokokontrastowa (Sun-Proof Light + Basalt Dark):**
   - W trybie jasnym zamiast oślepiającej bieli używamy ciepłego tła tynkowo-betonowego (`#F4F3EF`) z czysto białymi powierzchniami roboczymi (`#FFFFFF`) i wyraźnymi krawędziami `1dp` (`#DCD9D0`).
   - Główny akcent akcji to **bursztynowy pomarańcz roboczy** (`#C8530A` w Light -> kontrast ≥ 4.7:1 z białym tekstem; `#F07C2E` w Dark -> kontrast ≥ 7.8:1 z ciemnym tekstem).
   - Kolor techniczny/nawigacyjny to **stalowy błękit rysunkowy** (`#1E4E79` w Light / `#7DB8E8` w Dark) zarezerwowany dla statusu `PLANNED`, wolnej puli (`POOL`) i planów PDF.
   - Panel Web zakotwicza stały, ciemny pasek nawigacyjny z bazaltu (`#1B1E23`).
2. **Jednoznaczna typografia i dane tabelaryczne (`tnum`):**
   - Natywny krój systemu per OS (Roboto / SF Pro / system sans), bez fontów dekoracyjnych na kontrolkach.
   - Liczby tabelaryczne (`fontFeatureSettings = "tnum"`) dla telefonów (`+48 601 234 567`), dat, rozmiarów plików (`4.2 MB`) i liczników.
3. **Ergonomia rękawicowa na mobile, gęstość operacyjna na Web:**
   - Minimalne pole dotyku: **48×48 dp** (Android) / **44×44 pt** (iOS), odstęp min. `8 dp`.
   - Kluczowe przyciski akcji w terenie (`Pobierz z puli`, `Rozpocznij prace`, `Zakończ etap`, `Zgłoś brak`) mają wysokość **52 dp** i pełną szerokość kontenera.
4. **Element charakterystyczny (*Signature Move*): *Pas Cyklu Projektu* + *Pieczęć Archiwum (`CLOSED`)*:**
   - Każdy ekran szczegółów projektu otwiera kompaktowy, 4-krokowy **Pas Cyklu Projektu** (`Planowany` → `W toku` → `Do odbioru` → `Zamknięty`, z gałęzią ostrzegawczą `Opóźniony`) sprzężony bezpośrednio z główną akcją aktywnego etapu.
   - Status `CLOSED` przełącza projekt w nieodwracalny **Tryb Archiwum**: u góry pojawia się kamienny baner z ikoną kłódki, powodem zamknięcia (`closureReason`), datą (`closedAt`) i osobą zamykającą (`closedBy`), a wszystkie przyciski mutujące znikają z interfejsu.

### Czego unikamy (anty-wzorce)
- Brak emoji jako ikon — używamy wyłącznie wektorowych ikon (Material Symbols / SF Symbols / spójne SVG 24×24, stroke `1.8–2.0`).
- Brak jedno-stronnych pasków kolorowych (`border-left`) na zaokrąglonych kartach — status komunikuje **pigułka statusu (ikona + etykieta)** oraz pełne obramowanie `1dp`.
- Brak zagnieżdżonych kart w kartach — wewnątrz powierzchni stosujemy cienkie separatory (`1dp`) lub delikatne wcięte bloki tonalne (`surfaceContainerLow`).
- Brak wyskakujących modali tam, gdzie wystarczy akcja inline lub dolny arkusz (modal rezerwujemy dla nieodwracalnego `CLOSED` i jednorazowego hasła tymczasowego).
- Brak komunikowania statusu wyłącznie kolorem — każdy status ma jednocześnie **kolor + ikonę + czytelną etykietę tekstową**.

---

## 2. Tokeny kolorów (Material 3 `ColorScheme` + `JustDoneItExtendedColors`)

Wszystkie pary tekst/tło spełniają minimum **WCAG AA (≥ 4.5:1)**, a kluczowe etykiety terenowe **AAA (≥ 7:1)**.

### 2.1. Role podstawowe Material 3

| Rola M3 (`ColorScheme`) | Light (*Dzień na budowie*) | Dark (*Stan surowy / Noc*) | Zastosowanie |
|---|---|---|---|
| `primary` | `#C8530A` | `#F07C2E` | Główny przycisk CTA (`Pobierz`, `Rozpocznij`, `Zapisz`), aktywny element |
| `onPrimary` | `#FFFFFF` | `#1C0D03` | Tekst i ikony na `primary` |
| `primaryContainer` | `#FDECE0` | `#3D210E` | Tonalne przyciski, aktywny wskaźnik w Bottom Bar (Android), wyróżnienia |
| `onPrimaryContainer` | `#7C2F04` | `#FFD8BD` | Tekst na `primaryContainer` |
| `secondary` | `#1E4E79` | `#7DB8E8` | Linki techniczne, akcje wolnej puli, ikony PDF |
| `onSecondary` | `#FFFFFF` | `#0B2238` | Tekst na `secondary` |
| `secondaryContainer` | `#E4EEF7` | `#183047` | Pigułki filtrów aktywnych, tło sekcji informacyjnych |
| `onSecondaryContainer` | `#102E4A` | `#CFE5FA` | Tekst na `secondaryContainer` |
| `background` | `#F4F3EF` | `#111317` | Główne tło ekranu (ciepły tynk / bazalt) |
| `onBackground` | `#16181D` | `#F1F0EC` | Podstawowy tekst na tle |
| `surface` | `#FFFFFF` | `#1A1D23` | Karty projektów, wiersze list, arkusze, pola formularzy |
| `onSurface` | `#16181D` | `#F1F0EC` | Tytuły, główne treści |
| `surfaceVariant` / `surfaceContainer` | `#EAE7DF` | `#232730` | Paski narzędzi, tło segment control, nieaktywne chipy, nagłówki sekcji |
| `onSurfaceVariant` | `#525760` | `#A5AAB4` | Metadane, adresy, etykiety pomocnicze, placeholdery |
| `outline` | `#B8B3A6` | `#464C59` | Krawędzie pól input, przyciski outlined |
| `outlineVariant` | `#DCD9D0` | `#2E333E` | Hairline `1dp` między wierszami i krawędzie kart |
| `error` | `#B91C1C` | `#F87171` | Błędy walidacji, status `DELAYED`, `409 Conflict`, usuwanie |
| `onError` | `#FFFFFF` | `#330909` | Tekst na `error` |
| `errorContainer` | `#FDE8E8` | `#3D1616` | Banery błędów sieciowych (`Retry`), alert `DELAYED` |
| `onErrorContainer` | `#7F1D1D` | `#FECACA` | Tekst na `errorContainer` |

### 2.2. Role domenowe (`JustDoneItExtendedColors` przez `CompositionLocal`)

| Token domenowy | Light (tekst / tło / border) | Dark (tekst / tło / border) | Ikona |
|---|---|---|---|
| `statusPlanned` | `#1E4E79` / `#E4EEF7` / `#BFD7EC` | `#8CC4F2` / `#162B40` / `#264A6D` | Kalendarz / Zegar |
| `statusInProgress` | `#0F6B5E` / `#DEF4F0` / `#A7E2D8` | `#52D6C0` / `#112E2A` / `#1E524A` | Młotek / Play |
| `statusDelayed` | `#B91C1C` / `#FDE8E8` / `#F7BABA` | `#FCA5A5` / `#3B1515` / `#6B2525` | Trójkąt ostrzegawczy |
| `statusCompleted` | `#166534` / `#E2F6EA` / `#A8E0BE` | `#6EE7A0` / `#122E1E` / `#205234` | Checkmark w okręgu |
| `statusClosed` | `#474D57` / `#E6E4DD` / `#C9C5B9` | `#B3B8C2` / `#262A32` / `#3E4452` | Kłódka |
| `materialOpen` | `#C2410C` / `#FFF1E6` / `#F8C5A3` | `#FDBA74` / `#3B1E0D` / `#6E3818` | Alert / Paczka |
| `materialPrepared` | `#1D4ED8` / `#E8F0FE` / `#B8D0FB` | `#93C5FD` / `#172747` / `#28457D` | Wózek / Spakowane |
| `materialResolved` | `#15803D` / `#E2F6EA` / `#A8E0BE` | `#86EFAC` / `#122E1E` / `#205234` | Podwójny check |
| `webSidebarBg` | `#1B1E23` (stały ciemny bazalt) | `#0D0F12` | Lewa nawigacja Web |

---

## 3. Typografia, odstępy, zaokrąglenia i wysokość

### 3.1. Skala typograficzna (Compose Multiplatform `Typography`)

| Rola M3 | Rozmiar / Line-height | Waga | Tracking | Odpowiednik iOS HIG | Zastosowanie |
|---|---|---|---|---|---|
| `headlineLarge` | `28sp / 34sp` | Bold (700) | `-0.02em` | Large Title (`34pt` na top-level) | Tytuł głównego ekranu (iOS Large Title / Login) |
| `headlineSmall` | `22sp / 28sp` | SemiBold (600) | `-0.015em` | Title 2 (`22pt`) | Nazwa projektu na ekranie szczegółów |
| `titleMedium` | `16sp / 22sp` | SemiBold (600) | `0` | Headline (`17pt`) | Tytuł karty projektu, nagłówek sekcji, Top Bar |
| `bodyLarge` | `15sp / 22sp` | Regular (400) | `0` | Body (`17pt`) | Opisy, komentarze, `closureReason` |
| `bodyMedium` | `14sp / 20sp` | Regular (400) | `0` | Subheadline (`15pt`) | Adresy, nazwy narzędzi, metadane (baza Web) |
| `labelLarge` | `14sp / 20sp` | SemiBold (600) | `+0.01em` | Callout (`16pt` SemiBold) | Przyciski CTA, zakładki, segmenty |
| `labelMedium` | `12sp / 16sp` | SemiBold (600) | `+0.02em` | Footnote (`13pt`) | Pigułki statusów, etykiety pól, badge'e |
| `labelSmall` | `11sp / 14sp` | Medium (500) | `+0.02em` | Caption 2 (`11pt`) | Timestamp, licznik nieprzeczytanych, etykiety Bottom Bar |

### 3.2. Siatka odstępów i kształty
- **Jednostka bazowa:** `4dp` (`4 / 8 / 12 / 16 / 20 / 24 / 32 dp`).
- **Marginesy ekranu:** `16dp` na mobile (Android & iOS), `24dp` w panelu Web.
- **Zaokrąglenia (`Shapes`):**
  - `extraSmall` (`6dp`): pigułki statusów, badge roli, małe tagi.
  - `small` (`10dp`): pola input, przyciski na iOS/Web, chipy filtrów.
  - `medium` (`12dp` Android / `12pt` iOS / `10px` Web): karty projektów, bloki wcięte.
  - `large` (`16dp`–`24dp`): dolne arkusze (Bottom Sheet / iOS Sheet), modale.
  - `full` (`999dp`): pigułka aktywnego elementu Android M3 Navigation Bar, awatary, pigułki przycisków M3.

---

## 4. Adaptacja pod natywne wzorce OS (Android vs iOS vs Web)

Wspólna logika, stany (`StateFlow`) i tokeny żyją w `clients/shared/commonMain`. Warstwa UI w Compose Multiplatform używa lekkiej abstrakcji `LocalPlatformStyle` (`PlatformStyle.AndroidM3`, `PlatformStyle.IosNative`, `PlatformStyle.WebOffice`), dzięki czemu jeden kod ekranów zachowuje **autentyczne wzorce każdego systemu**:

| Element UI | Android (Material 3) | iOS (HIG / Native iPhone) | Web (Panel biurowy) |
|---|---|---|---|
| **Nawigacja główna** | Dolny **M3 Navigation Bar** (3–4 sekcje, pigułkowy wskaźnik aktywnej ikony, `80dp` + insets) | Dolny półprzezroczysty **iOS Tab Bar** (cienka linia górna, brak pigułki, aktywny tint `#C8530A`, home indicator) | Stały lewy **Bazaltowy Sidebar** (`240px`) + główny przycisk `+ Nowy projekt` |
| **Górny pasek** | **M3 Top App Bar** (tytuł wyrównany do lewej, akcje po prawej, `64dp`) | **Large Title** (`34pt Bold`) zwijany przy scrollu do wyśrodkowanego `17pt` inline; powrót z napisem `< Projekty` + gest krawędziowy | **Top Workspace Bar** (`60px`): tytuł sekcji, wyszukiwarka globalna, chipy filtrów, przełącznik motywu |
| **Tworzenie (`POST /projects`)** | **Extended / Standard FAB** w prawym dolnym rogu (wyłącznie 1 FAB na ekranie) | Przycisk **`+`** w prawym górnym rogu paska nawigacyjnego (nigdy FAB!) | Przycisk Primary **`+ Nowy projekt`** w sidebarze i prawym górnym rogu |
| **Filtry projektów** | Poziomy rząd **M3 Filter Chips** (`Aktywne`, `Pula`, `Do odbioru`, `Zamknięte`) | Natywny **iOS Segmented Control** (`Aktywne \| Pula \| Odbiór \| Archiwum`) + pole Search Bar z lupą | Pasek zakładek z licznikami + pole szukania + sortowanie kolumn |
| **Listy i grupowanie** | Karty `12dp` na tle `#F4F3EF` z wyraźnym obramowaniem `1dp` i odstępem `10dp` | **Inset Grouped Lists** (biały blok `12pt` z cienkimi separatorami wciętymi od lewej i szewronami `>`) | **Widok Master-Detail:** tabela/lista projektów po lewej (`420–480px` lub 55%) + żywy panel szczegółów po prawej (45%) |
| **Formularze akcji** | **M3 Modal Bottom Sheet** z uchwytem u góry | **iOS Sheet** z paskiem `Anuluj` (lewa) / tytuł (środek) / `Zapisz` (prawa) | Panel boczny (Drawer) lub wycentrowany dialog `480px` |
| **Potwierdzenie `CLOSED`** | **M3 AlertDialog** z wymaganym polem `closureReason` i przyciskiem `Zamknij definitywnie` | Natywny **iOS Sheet / Alert** z wyraźnym ostrzeżeniem o nieodwracalności | Modal potwierdzenia z polem `closureReason` i podsumowaniem blokady |
| **Komunikaty / Retry** | **M3 Snackbar** nad Bottom Bar z akcją `Ponów` | Górny/dolny kompaktowy **Banner** w stylu iOS z przyciskiem `Ponów` | Toast w prawym dolnym rogu + inline baner w formularzu |

---

## 5. Architektura ekranów i macierz widoczności ról

### 5.1. Mapa ekranów (9 przepływów pokrywających 100% API `/api/v1`)

1. **Logowanie (`POST /auth/login`)**
   - Pole numeru telefonu (klawiatura numeryczna, podpowiedź formatu `PL` / `+48`, brak wycieku informacji o istnieniu konta przy `401`).
   - Pole hasła z przełącznikiem widoczności.
   - Obsługa `429 Too Many Requests`: baner z odliczaniem na bazie nagłówka `Retry-After` i zablokowaniem przycisku na czas limitu.
2. **Wymuszona zmiana hasła (`mustChangePassword = true` -> `POST /auth/change-password`)**
   - Pełnoekranowa blokada (brak dostępu do zakładek głównych; serwer również zwraca `403 PASSWORD_CHANGE_REQUIRED`).
   - Jasny checklist wymagań na żywo: min. 10 znaków, max 72 bajty UTF-8, różne od aktualnego.
   - Po sukcesie płynne wejście do aplikacji bez ponownego logowania (backend zwraca świeży `TokenPairResponse`).
3. **Lista projektów i Wolna Pula (`GET /projects?view=ACTIVE|POOL|COMPLETED|CLOSED`)**
   - Każdy wiersz/karta pokazuje od razu: **tytuł**, **adres**, **pigułkę statusu**, **opiekuna (`supervisor`)**, **liczbę przypisanych** lub wyraźną akcję **`Pobierz z puli` (`claim`)** w widoku `POOL` oraz **badge otwartych braków materiałowych** (jeśli > 0).
   - **Obsługa wyścigu `409 STAGE_ALREADY_CLAIMED`:** natychmiastowy komunikat „Inny pracownik właśnie pobrał ten projekt” + odświeżenie listy `POOL`.
   - **Empty states:** pomocny komunikat z akcją (np. w `Aktywne` dla pracownika bez przypisań — bezpośredni przycisk „Przejdź do Wolnej puli”).
4. **Szczegóły projektu i główny etap (`GET /projects/{id}` + `PATCH` + `start`/`complete`/`status`)**
   - **Nagłówek + Pas Cyklu Projektu** (`PLANNED` → `IN_PROGRESS` → `COMPLETED` → `CLOSED`, opcjonalnie stan ostrzegawczy `DELAYED`).
   - Jeśli `status == CLOSED`: **Pieczęć Archiwum** na samej górze (powód `closureReason`, data, kto zamknął) i ukrycie wszystkich akcji edycji/dodawania.
   - **Zakładki podrzędne (Mobile) / Pasek tabów inspektora (Web):**
     - **Etap i ekipa:** główny przycisk roboczy (`Pobierz z puli` / `Rozpocznij prace` / `Zakończ etap` z polem `completionSummary`), sekcja **Narzędzia do zabrania (`toolsToBring`)** (z edycją dla `ADMIN`/`SUPERVISOR`), lista **Przypisanych pracowników** (dodawanie/odpinanie dla `ADMIN`/`SUPERVISOR`), historia zmian statusu.
     - **Braki materiałowe:** oddzielona od komentarzy lista zgłoszeń ze statusami `OPEN` → `PREPARED` → `RESOLVED` i przyciskiem `+ Zgłoś brak`.
     - **Załączniki:** podział na **Plany PDF (`PLAN_PDF`)** (upload tylko `ADMIN`/`SUPERVISOR`) oraz **Zdjęcia z budowy (`SITE_PHOTO` / `STAGE_PHOTO`)**, limit `15 MB`, podgląd / pobieranie (`Content-Disposition`), usuwanie (worker tylko własne, zablokowane po `CLOSED`).
     - **Komentarze:** wątek *append-only* z polem wysyłania na dole (zablokowane po `CLOSED`).
   - **Menu zarządzania statusem (`ADMIN` / przypisany `SUPERVISOR`):** oznacz `DELAYED`, cofnij `COMPLETED → IN_PROGRESS`, zmień opiekuna (tylko `ADMIN`), **Zamknij projekt (`CLOSED`)** (modal z wymaganym niepustym `closureReason`).
5. **Braki materiałowe (`MaterialRequest`) + Odporność na słaby zasięg (`Retry` + `Idempotency-Key`)**
   - Formularz zawiera: nazwę materiału (`itemName`), ilość/uwagi (`quantityNote`).
   - Przy błędzie sieci formularz **NIE czyści wpisanych danych** i pokazuje baner z zapisanym tym samym `Idempotency-Key` oraz przyciskiem **`Ponów wysyłkę`** (gwarancja braku duplikatów).
   - `ADMIN` i przypisany `SUPERVISOR` mają jedno-klikowe przyciski przejścia statusu: `Oznacz jako przygotowane (PREPARED)` → `Oznacz jako dostarczone (RESOLVED)`.
6. **Załączniki (`Attachment`)**
   - Oddzielny rząd kart PDF (ikona dokumentu, nazwa pliku, rozmiar w `tnum`, przycisk Podgląd/Pobierz) oraz siatka zdjęć (2 kolumny na mobile, 3 na Web) z metką typu (`Zdjęcie z budowy` / `Zdjęcie etapu`).
   - Walidacja rozmiaru (`max 15 MB`) i typu (`PDF / JPG / PNG / WebP`) przed wysłaniem oraz obsługa `413 FILE_TOO_LARGE` / `409 ATTACHMENT_QUOTA_EXCEEDED`.
7. **Komentarze (`ProjectComment`)**
   - Chronologiczny wątek *append-only* (autor + rola + godzina + treść), wyraźny podpis „Komentarze są trwałe i służą do ustaleń — braki materiałowe zgłaszaj w zakładce Braki”.
   - Zachowanie treści w polu i przycisk `Ponów` z tym samym `Idempotency-Key` przy braku zasięgu.
8. **Powiadomienia (`GET /notifications`)**
   - Czerwono-bursztynowy licznik `unreadCount` na ikonie w nawigacji.
   - Lista z wyraźnym wyróżnieniem nieprzeczytanych (subtelny tint `primaryContainer` + kropka) i ikoną typu (`MATERIAL_REQUEST_CREATED`, `MATERIAL_REQUEST_STATUS_CHANGED`, `STAGE_ASSIGNED`, `SUPERVISOR_CHANGED`, `PROJECT_CLOSED`).
   - Przycisk `Oznacz wszystkie jako przeczytane` w nagłówku; kliknięcie pozycji oznacza ją jako przeczytaną i przechodzi wprost do projektu.
9. **Zespół i Profil (`/users` + `/me`)**
   - **`ADMIN`:** pełna lista kont (aktywne i nieaktywne), filtr/szukanie, `+ Dodaj pracownika`, edycja roli/specjalizacji/aktywności, `Resetuj hasło` (wyświetla **jednorazowy dialog z `temporaryPassword`** i przyciskiem `Kopiuj` + ostrzeżeniem, że hasło nie będzie pokazane ponownie).
   - **`SUPERVISOR`:** podgląd tylko aktywnych członków zespołu (read-only, bez przycisków edycji i resetu hasła).
   - **`WORKER`:** brak zakładki `Zespół`; w `Profilu` widzi swoje dane (`/me`), przełącznik motywu Light/Dark, `Zmień hasło` oraz `Wyloguj`.

### 5.2. Skrócona macierz widoczności kontrolek per rola

| Kontrolka / Ekran | `ADMIN` | `SUPERVISOR` | `WORKER` |
|---|---|---|---|
| Zakładka **Zespół** | Pełny CRUD + reset hasła | Podgląd aktywnych (read-only) | Ukryta |
| Przycisk **`+ Nowy projekt`** | Widoczny (wybór dowolnego supervisora) | Widoczny (przypisany jako supervisor) | Ukryty |
| Przycisk **`Pobierz z puli` (`claim`)** | Widoczny w `POOL` | Widoczny w `POOL` | Widoczny w `POOL` |
| Edycja `toolsToBring` i przypisań | Tak (do `CLOSED`) | Tak — własne projekty (do `CLOSED`) | Nie (tylko podgląd) |
| **`Rozpocznij` / `Zakończ` etap** | Tak (do `CLOSED`) | Tak — opiekun/przypisany | Tak — gdy przypisany |
| Zmiana statusu (`DELAYED`, `CLOSED`, cofnięcie `COMPLETED`) | Tak | Tak — własne projekty | Ukryte |
| Zmiana `supervisorId` | Tak | Ukryte | Ukryte |
| Zgłoszenie braku / Komentarz / Zdjęcia | Tak (do `CLOSED`) | Tak — własne (do `CLOSED`) | Tak — przypisane (do `CLOSED`) |
| Zmiana statusu braku (`PREPARED`/`RESOLVED`) | Tak (do `CLOSED`) | Tak — własne (do `CLOSED`) | Tylko podgląd |
| Upload `PLAN_PDF` | Tak (do `CLOSED`) | Tak — własne (do `CLOSED`) | Ukryte |
| Usuwanie załącznika | Dowolny (do `CLOSED`) | Własne projekty (do `CLOSED`) | Tylko własny plik (do `CLOSED`) |

---

## 6. Wskazówki wdrożeniowe dla Compose Multiplatform (`clients/shared`)

Cały projekt graficzny (Android M3, iOS HIG-style i panel Web) jest zaprojektowany tak, aby w **100% dało się go zaimplementować w czystym Jetpack Compose / Compose Multiplatform (`commonMain`)** bez uciekania się do osobnych ekranów w SwiftUI czy HTML/CSS.

1. **Jedno źródło tokenów:** utwórz pakiet `pl.kamilbaziak.justdoneit.ui.theme` w `clients/shared/src/commonMain/` z plikami:
   - `Color.kt` (`LightColorScheme`, `DarkColorScheme`, `JustDoneItExtendedColors`, `LocalExtendedColors`)
   - `Type.kt` (`JustDoneItTypography` z `fontFeatureSettings = "tnum"` dla stylów danych)
   - `Shape.kt` (`JustDoneItShapes`)
   - `Theme.kt` (`JustDoneItTheme(darkTheme, platformStyle, content)`)
2. **Adaptacja OS w 100% w Compose (`commonMain`):**
   - Przekazuj `PlatformStyle` (`AndroidM3`, `IosNative`, `WebOffice`) przez `CompositionLocalProvider` z `expect val currentPlatformStyle: PlatformStyle`.
   - Buduj małe, reużywalne prymitywy na bazie standardowych komponentów Compose (`foundation` + `material3`):
     - **Android M3:** `Scaffold`, `TopAppBar`, `NavigationBar` / `NavigationBarItem`, `ExtendedFloatingActionButton`, `FilterChip`, `OutlinedCard`, `ModalBottomSheet`, `AlertDialog`, `SnackbarHost`.
     - **iOS HIG-style (czysty Compose):** `LargeTitleHeader` (item na początku `LazyColumn` + akcja `+` w górnym pasku zamiast FAB), `SegmentedControl` (`Row` + `Surface(RoundedCornerShape(9.dp))` z animowanym tłem aktywnej opcji), `InsetGroupedList` (`Surface(RoundedCornerShape(12.dp))` + `HorizontalDivider(Modifier.padding(start = 16.dp))` + ikona `ChevronRight`), `IosBottomTabBar` (`Surface` + `Row` + `navigationBarsPadding()` bez pigułki M3), `ModalBottomSheet` z paskiem `Anuluj` / `Zapisz` i `safeDrawingPadding()`.
     - **Web Panel Biurowy (czysty Compose):** `BoxWithConstraints` / `WindowSizeClass` przełączający layout na `Row { PermanentSidebar(228.dp); MasterDetailPane(weight(0.55f), weight(0.45f)) }`, `PrimaryTabRow`, `OutlinedTextField`, `LazyColumn`, `Dialog`.
   - Wspólne komponenty domenowe (identyczne na wszystkich platformach): `StatusPill`, `LifecycleRail`, `ClosedArchiveBanner`, `RetryBanner`, `MaterialRequestRow`, `AttachmentGrid`.
3. **Stany obowiązkowe każdego ekranu:**
   - `Loading` (szkielety `Shimmer` zamiast gołego spinnera w środku ekranu),
   - `Content` (z uwzględnieniem roli i `isClosed`),
   - `Empty` (czytelny opis + konkretna akcja),
   - `Error / Offline` (komunikat RFC 9457 `ProblemDetail.detail` + `Ponów` bez utraty danych formularza).
4. **Dostępność (A11y) i weryfikacja:**
   - Testuj tryb jasny i ciemny oraz skalowanie czcionek (`font_scale = 1.3` na Androidzie, Large Dynamic Type na iOS).
   - Wszystkie elementy klikalne bez etykiety tekstowej muszą mieć `contentDescription` po polsku.
