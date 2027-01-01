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
- Shared Web compilation: `./gradlew :shared:compileKotlinWasmJs :shared:compileKotlinJs`
- Compose UI & unit tests (Robolectric, no emulator): `./gradlew :androidApp:testDebugUnitTest`
- Visual regression screenshots (Roborazzi):
  - Record/update golden PNGs (`androidApp/src/test/screenshots/`): `./gradlew :androidApp:recordRoborazziDebug`
  - Verify against golden PNGs (diffs written to `androidApp/build/outputs/roborazzi/`): `./gradlew :androidApp:verifyRoborazziDebug`
- Release R8 build: `./gradlew :androidApp:assembleRelease`

### Android E2E (Maestro)
Clickable end-to-end flows live in [e2e/maestro](e2e/maestro) (`01`–`04`) and target the local dev backend (`SPRING_PROFILES_ACTIVE=dev` with `DevDemoDataSeeder`).

1. Install Maestro CLI (macOS): `brew tap mobile-dev-inc/tap && brew install mobile-dev-inc/tap/maestro`
2. Start a clean dev backend on `http://localhost:8080` and boot an Android emulator.
3. Install the emulator debug APK:
   `./gradlew :androidApp:installDebug --no-configuration-cache --no-build-cache -Pjustdoneit.debugApiBaseUrl=http://10.0.2.2:8080/api/v1`
4. Run all flows with JUnit XML & debug screenshots:
   `./e2e/maestro/run_android_e2e.sh`
   Reports are saved to `clients/build/reports/maestro/maestro-junit.xml`.

### CI/CD
- Declarative Jenkins pipeline: [../Jenkinsfile](../Jenkinsfile) (`Backend Check` -> `KMP Unit & CommonTest` -> `Compose UI & Roborazzi Visual Gate` -> `Android Emulator + Maestro E2E` -> `Release R8 Assemble & Artifact Gate`).
- GitHub Actions workflow: [../.github/workflows/clients-ci.yml](../.github/workflows/clients-ci.yml).
