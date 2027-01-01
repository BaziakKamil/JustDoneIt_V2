# Third-Party Notices & License Compliance (`JustDoneIt v2`)

This document records third-party libraries, Gradle plugins, build tools, development container images, and external assets used by **JustDoneIt v2** (`backend/` and `clients/`), verified against the proprietary repository license ([LICENSE](LICENSE)).

> **Maintenance rule:** Every new dependency, plugin, font, icon pack, or external asset added to `backend/` or `clients/` (`libs.versions.toml`, `build.gradle.kts`, SPM/npm, or asset folders) must have its SPDX identifier checked against [LICENSE](LICENSE) and be recorded here.

---

## 1. Compliance Summary

- **Project license:** Proprietary / All rights reserved (`Copyright (c) 2026 Kamil Baziak`).
- **Strong copyleft (`GPL`, `AGPL`, `SSPL`):** **0 direct dependencies.**
- **Weak copyleft flags (review when distributing/statically linking):**
  - `ch.qos.logback:logback-classic:1.6.6` (transitive JVM logging dependency via Spring Boot starters) — dual-licensed **`EPL-2.0 OR LGPL-2.1-only`**. Elect `EPL-2.0`; dynamically loaded on the JVM backend classpath (not statically linked or bundled into client binaries).
  - `org.junit.jupiter:*` / `org.junit.platform:junit-platform-launcher:6.1.3` — **`EPL-2.0`**, **`test-only`** (never shipped in runtime artifacts).
  - *Note:* `org.hibernate.orm:hibernate-core:7.4.15.Final` (via `spring-boot-starter-data-jpa`) is **`Apache-2.0`** (verified in cached POM).
- **Fonts & Brand Assets:**
  - **No bundled third-party font files** (`.ttf`/`.otf`/`.woff*`). Typography uses `FontFamily.Default` (OS system fonts).
  - Brand logos and launcher icons (`docs/brand/`, `clients/shared/src/commonMain/composeResources/drawable/`, `clients/androidApp/src/main/res/`, `clients/iosApp/iosApp/Assets.xcassets/`) are **first-party original assets**.
  - UI icons come from `org.jetbrains.compose.material:material-icons-extended` (**`Apache-2.0`**, listed below).
- **Client native package managers & lockfiles:**
  - **iOS (`clients/iosApp/`):** No Swift Package Manager, CocoaPods, or Carthage dependencies. Links only Apple system frameworks and the first-party KMP `Shared` framework.
  - **Web (`clients/webApp/`):** No hand-authored `package.json`, external CDN scripts, or third-party CSS/JS assets. Auto-generated Kotlin/JS webpack build-toolchain lockfiles exist at `clients/kotlin-js-store/yarn.lock` and `clients/kotlin-js-store/wasm/yarn.lock` (build/dev tooling managed by the Kotlin Gradle plugin).
- **Attribution requirement:** Include this `THIRD_PARTY_NOTICES.md` (and applicable Apache-2.0 / MIT / BSD-2-Clause license texts and NOTICE files) with any distributed binary/package of `backend/` or `clients/`.

*License verification sources: cached Maven POMs under `~/.gradle/caches/modules-2/files-2.1` (December 2026) and official upstream repositories.*

---

## 2. `backend/` — Runtime Libraries

| Name / Coordinates | Version | SPDX License | Copyright / License Source | Scope | Attribution / Notice Notes |
|---|---|---|---|---|---|
| `org.springframework.boot:spring-boot-starter-webmvc` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.springframework.boot:spring-boot-starter-security` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.springframework.security:spring-security-oauth2-jose` | `7.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.springframework.boot:spring-boot-starter-data-jpa` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Includes Hibernate ORM `7.4.15.Final` (`Apache-2.0`) |
| `org.springframework.boot:spring-boot-starter-flyway` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.springframework.boot:spring-boot-starter-validation` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.springframework.boot:spring-boot-starter-actuator` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.kotlin:kotlin-reflect` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `tools.jackson.module:jackson-module-kotlin` | `3.1.8` (BOM) | `Apache-2.0` | FasterXML — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | `3.2.1` | `Apache-2.0` | springdoc — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice (bundles Swagger UI assets when enabled) |
| `com.googlecode.libphonenumber:libphonenumber` | `9.0.45` | `Apache-2.0` | Google Inc. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `com.github.ben-manes.caffeine:caffeine` | `3.3.1` (BOM) | `Apache-2.0` | Ben Manes — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.flywaydb:flyway-database-postgresql` | `12.11.0` (BOM) | `Apache-2.0` | Redgate / Flyway — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `runtime` | Retain Apache-2.0 notice |
| `org.postgresql:postgresql` | `42.7.14` (BOM) | `BSD-2-Clause` | PostgreSQL Global Development Group — [LICENSE](https://jdbc.postgresql.org/about/license.html) | `backend` / `runtime` | Retain BSD-2-Clause copyright notice |

### Notable Transitive Runtime Flag (`backend/`)

| Name / Coordinates | Version | SPDX License | Copyright / License Source | Scope | Attribution / Notice Notes |
|---|---|---|---|---|---|
| `ch.qos.logback:logback-classic` | `1.6.6` (transitive) | `EPL-2.0 OR LGPL-2.1-only` | QOS.ch — [LICENSE](https://logback.qos.ch/license.html) | `backend` / `runtime` (transitive) | Weak copyleft: elect `EPL-2.0`; dynamically loaded on JVM |

---

## 3. `backend/` — Test-Only Libraries

| Name / Coordinates | Version | SPDX License | Copyright / License Source | Scope | Attribution / Notice Notes |
|---|---|---|---|---|---|
| `org.springframework.boot:spring-boot-starter-test` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `test-only` | Not distributed in runtime artifact |
| `org.springframework.boot:spring-boot-starter-webmvc-test` | `4.2.0` (BOM) | `Apache-2.0` | Spring / Broadcom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `test-only` | Not distributed in runtime artifact |
| `org.testcontainers:testcontainers-postgresql` | `2.0.5` (BOM) | `MIT` | Testcontainers contributors — [LICENSE](https://opensource.org/licenses/MIT) | `backend` / `test-only` | Not distributed in runtime artifact |
| `org.jetbrains.kotlin:kotlin-test-junit5` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `backend` / `test-only` | Not distributed in runtime artifact |
| `org.junit.platform:junit-platform-launcher` | `6.1.3` (BOM) | `EPL-2.0` | JUnit Team — [LICENSE](https://www.eclipse.org/legal/epl-v20.html) | `backend` / `test-only` | Weak copyleft, test-only (not shipped) |

---

## 4. `backend/` — Build Plugins & Local Development Infrastructure

| Name / Coordinates | Version | SPDX License | Source | Scope | Notes |
|---|---|---|---|---|---|
| `org.jetbrains.kotlin.jvm` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `backend` / `build-only` | Gradle plugin |
| `org.jetbrains.kotlin.plugin.spring` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `backend` / `build-only` | Gradle plugin |
| `org.jetbrains.kotlin.plugin.jpa` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `backend` / `build-only` | Gradle plugin |
| `org.springframework.boot` | `4.2.0` | `Apache-2.0` | Spring / Broadcom | `backend` / `build-only` | Gradle plugin |
| `io.spring.dependency-management` | `1.1.7` | `Apache-2.0` | Spring / Broadcom | `backend` / `build-only` | Gradle plugin |
| Gradle Wrapper | `9.9.3` | `Apache-2.0` | Gradle Inc. | `backend` / `build-only` | Build tool |
| Docker image `postgres:17-alpine` | `17-alpine` | `PostgreSQL` | PostgreSQL Global Development Group | `backend` / `dev-only` | External local DB service (never bundled) |

---

## 5. `clients/` — Runtime Libraries (`:shared`, `:androidApp`, `:webApp`)

| Name / Coordinates | Version | SPDX License | Copyright / License Source | Scope | Attribution / Notice Notes |
|---|---|---|---|---|---|
| `org.jetbrains.compose.runtime:runtime` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.compose.foundation:foundation` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.compose.material3:material3` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.compose.ui:ui` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.compose.components:components-resources` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.compose.ui:ui-tooling-preview` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Preview annotations |
| `org.jetbrains.compose.material:material-icons-extended` | `1.7.3` | `Apache-2.0` | JetBrains / Google — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice (Material Icons pack) |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `2.11.1` | `Apache-2.0` | The Android Open Source Project — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.11.1` | `Apache-2.0` | The Android Open Source Project — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.androidx.navigation:navigation-compose` | `2.10.0` | `Apache-2.0` | JetBrains / AOSP — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `androidx.activity:activity-compose` | `1.13.0` | `Apache-2.0` | The Android Open Source Project — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`:androidApp`) | Retain Apache-2.0 notice |
| `androidx.datastore:datastore-preferences` | `1.3.0` | `Apache-2.0` | The Android Open Source Project — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`:androidApp`) | Retain Apache-2.0 notice |
| `io.ktor:ktor-client-core` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.ktor:ktor-client-content-negotiation` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.ktor:ktor-serialization-kotlinx-json` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.ktor:ktor-client-auth` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.ktor:ktor-client-okhttp` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`androidMain`) | Pulls OkHttp (`Apache-2.0`) |
| `io.ktor:ktor-client-darwin` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`iosMain`) | Retain Apache-2.0 notice |
| `io.ktor:ktor-client-js` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`webMain`) | Retain Apache-2.0 notice |
| `org.jetbrains.kotlinx:kotlinx-coroutines-core` | `1.11.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.kotlinx:kotlinx-datetime` | `0.9.1` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `org.jetbrains.kotlin-wrappers:kotlin-browser` | `2026.12.1` | `Apache-2.0` | JetBrains s.r.o. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`jsMain`) | Retain Apache-2.0 notice |
| `io.insert-koin:koin-core` | `4.2.2` | `Apache-2.0` | Kotzilla / Koin — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.insert-koin:koin-compose` | `4.2.2` | `Apache-2.0` | Kotzilla / Koin — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.insert-koin:koin-compose-viewmodel` | `4.2.2` | `Apache-2.0` | Kotzilla / Koin — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.insert-koin:koin-android` | `4.2.2` | `Apache-2.0` | Kotzilla / Koin — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`:androidApp`) | Retain Apache-2.0 notice |
| `com.google.crypto.tink:tink-android` | `1.24.0` | `Apache-2.0` | Google LLC — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` (`:androidApp`) | Retain Apache-2.0 notice |
| `io.coil-kt.coil3:coil-compose` | `3.7.0` | `Apache-2.0` | Coil Contributors — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |
| `io.coil-kt.coil3:coil-network-ktor3` | `3.7.0` | `Apache-2.0` | Coil Contributors — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0.txt) | `clients` / `runtime` | Retain Apache-2.0 notice |

---

## 6. `clients/` — Debug/Tooling, Test-Only & Build Plugins

| Name / Coordinates | Version | SPDX License | Source | Scope | Notes |
|---|---|---|---|---|---|
| `org.jetbrains.compose.ui:ui-tooling` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `debug-only` | Tooling/debug builds only |
| `androidx.compose.ui:ui-test-manifest` | `1.13.0` | `Apache-2.0` | The Android Open Source Project | `clients` / `debug-only` | Debug Compose test manifest only |
| `org.jetbrains.kotlin:kotlin-test` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `test-only` | Not distributed |
| `org.jetbrains.kotlin:kotlin-test-junit` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `test-only` | Not distributed |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.11.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `test-only` | Not distributed |
| `io.ktor:ktor-client-mock` | `3.6.2` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `test-only` | Not distributed |
| `androidx.test:runner` | `1.7.0` | `Apache-2.0` | The Android Open Source Project | `clients` / `test-only` | Not distributed |
| `androidx.test.ext:junit` | `1.3.0` | `Apache-2.0` | The Android Open Source Project | `clients` / `test-only` | Not distributed |
| `androidx.compose.ui:ui-test-junit4` | `1.13.0` | `Apache-2.0` | The Android Open Source Project | `clients` / `test-only` | Not distributed |
| `org.robolectric:robolectric` | `4.18.1` | `MIT` | Robolectric Contributors — [LICENSE](https://opensource.org/licenses/MIT) | `clients` / `test-only` | Not distributed |
| `io.github.takahirom.roborazzi:roborazzi` | `1.84.0` | `Apache-2.0` | takahirom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `clients` / `test-only` | Not distributed |
| `io.github.takahirom.roborazzi:roborazzi-compose` | `1.84.0` | `Apache-2.0` | takahirom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `clients` / `test-only` | Not distributed |
| `io.github.takahirom.roborazzi` (Gradle plugin) | `1.84.0` | `Apache-2.0` | takahirom — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `clients` / `build-only` | Gradle plugin |
| Maestro CLI (`mobile-dev-inc/tap/maestro`) | `2.14.0` | `Apache-2.0` | Mobile.dev Inc. — [LICENSE](https://www.apache.org/licenses/LICENSE-2.0) | `clients` / `dev-only` | External E2E test runner CLI (never bundled) |
| `com.android.application` | `9.3.1` | `Apache-2.0` | Google / Android Tools | `clients` / `build-only` | Gradle plugin |
| `com.android.kotlin.multiplatform.library` | `9.3.1` | `Apache-2.0` | Google / Android Tools | `clients` / `build-only` | Gradle plugin |
| `org.jetbrains.compose` | `1.13.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `build-only` | Gradle plugin |
| `org.jetbrains.kotlin.plugin.compose` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `build-only` | Gradle plugin |
| `org.jetbrains.kotlin.multiplatform` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `build-only` | Gradle plugin |
| `org.jetbrains.kotlin.plugin.serialization` | `2.5.0` | `Apache-2.0` | JetBrains s.r.o. | `clients` / `build-only` | Gradle plugin |
| Gradle Wrapper | `9.9.3` | `Apache-2.0` | Gradle Inc. | `clients` / `build-only` | Build tool |
