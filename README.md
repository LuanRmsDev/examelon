# Examelon

One app that adapts to every English exam. Kotlin Multiplatform monorepo: Android, iOS and backend.

Product and architecture docs: [docs/README.md](docs/README.md) (start there).

## Layout

| Path | What | CI workflow |
| --- | --- | --- |
| `shared/` | KMP module: domain models, validation, objective scoring, API types. Used by the apps **and** the server. | both |
| `composeApp/` | Compose Multiplatform UI shared by Android, iOS and web | `app.yml` |
| `androidApp/` | Android application entry point | `app.yml` |
| `iosApp/` | Xcode wrapper (SwiftUI host for the Compose UI) | `app.yml` |
| `server/` | Ktor backend | `backend.yml` |
| `design-system/` | Tokens, components, screens, logos, app icons (start at `design-system/CLAUDE.md`) | — |
| `docs/` | Product context pack | — |

Each workflow runs only when its paths change. A change to `shared/` or the Gradle build runs both.

## Common commands

```sh
SUPABASE_URL=https://<project-ref>.supabase.co ./gradlew :server:run   # backend on http://localhost:8080 (GET /health, GET /v1/me)
./gradlew :server:test                     # backend tests
./gradlew :androidApp:assembleDebug        # Android debug APK
./gradlew :androidApp:installDebug         # install on a connected device/emulator
./gradlew :composeApp:wasmJsBrowserDevelopmentRun   # web app on http://localhost:3000
./gradlew :shared:allTests                 # shared tests on every target
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64   # iOS framework (needs Xcode)
```

The backend checks Supabase Auth access tokens against the project's public signing keys, so `SUPABASE_URL` is the only setting it needs (no secret).

Requirements: JDK 17+, Android SDK (compileSdk 37), and full Xcode for iOS.
