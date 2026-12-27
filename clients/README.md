# JustDoneIt Clients (KMP + Compose Multiplatform)

Standalone Gradle project for Android, iOS, and Web (`wasmJs` + `js`) clients sharing business logic, networking, and Compose Multiplatform UI in `:shared`.

## Modules

- `:shared` ([shared/src](shared/src)) — shared KMP code and Compose Multiplatform UI (`commonMain`, `androidMain`, `iosMain`, `jsMain`, `wasmJsMain`, `commonTest`).
- `:androidApp` ([androidApp](androidApp)) — Android application entry point (`pl.kamilbaziak.justdoneit`).
- `iosApp` ([iosApp](iosApp)) — Xcode project hosting `MainViewController` from `:shared`.
- `:webApp` ([webApp](webApp)) — Web entry point (`webMain` targeting both `wasmJs` and `js`).

## Common Commands (run inside `clients/`)

### Build & Run
- Android debug APK: `./gradlew :androidApp:assembleDebug`
- Web (Wasm, modern browsers): `./gradlew :webApp:wasmJsBrowserDevelopmentRun`
- Web (JS fallback): `./gradlew :webApp:jsBrowserDevelopmentRun`
- iOS: open `clients/iosApp/iosApp.xcodeproj` in Xcode or run the iOS configuration from Android Studio (macOS required).

### Tests & Verification
- Shared unit tests (JVM host): `./gradlew :shared:testAndroidHostTest`
- Shared metadata compilation: `./gradlew :shared:compileCommonMainKotlinMetadata`
- Shared iOS simulator tests (macOS): `./gradlew :shared:iosSimulatorArm64Test`
- Shared Web tests: `./gradlew :shared:wasmJsTest` / `./gradlew :shared:jsTest`
