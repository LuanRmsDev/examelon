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

Set `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` and `R2_PUBLIC_BASE_URL` to serve the listen & repeat catalog from Supabase Postgres and its audio from the R2 bucket. Load it first with `./gradlew :server:migrateAudio` (see `server/src/main/resources/listen-repeat/README.md`). Without them the server uses the bundled clips.

The backend checks Supabase Auth access tokens against the project's public signing keys, so `SUPABASE_URL` is the only setting it needs (no secret).

## Listen & repeat (first feature)

Home → **Listen & repeat**. Press Listen, then the microphone, say the sentence, and get an instant score. 200 CC0 clips (Mozilla Common Voice, 21 accents) are bundled in `server/src/main/resources/listen-repeat/`; see the README there.

Scoring needs speech recognition on the backend, which runs [whisper.cpp](https://github.com/ggml-org/whisper.cpp) locally (free, no API key). One-time setup:

```sh
brew install whisper-cpp
mkdir -p ~/.examelon && curl -L -o ~/.examelon/ggml-base.en.bin \
  https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en.bin
```

Then run the backend with the model, and the web app in a second terminal:

```sh
SUPABASE_URL=https://<project-ref>.supabase.co WHISPER_MODEL=$HOME/.examelon/ggml-base.en.bin ./gradlew :server:run
./gradlew :composeApp:wasmJsBrowserDevelopmentRun   # http://localhost:3000 (allow the microphone)
```

Without `WHISPER_MODEL` the backend still starts and plays clips, but scoring answers 503. On the Android emulator the app reaches the backend at `10.0.2.2:8080`; a physical device needs your computer's LAN address in `AppConfig.apiBaseUrl`. Set `WHISPER_CLI` if the binary is not `whisper-cli` on your PATH, and `CORS_ORIGINS` for a deployed web app.

Requirements: JDK 17+, Android SDK (compileSdk 37), and full Xcode for iOS.
