# Local development

How to run the apps and the server on your machine and test them. For production or a new environment see [environment-setup.md](environment-setup.md).

Requirements: JDK 17+, Android SDK (compileSdk 37), full Xcode for iOS.

To test without any credentials, use `tools/qa/start.sh exams/<code>`. It starts a throwaway database, a fake sign-in, the content, the web app against the local API and a headless Chrome; see `tools/qa/README.md`. The commands below use the real Supabase project.

```sh
SUPABASE_URL=https://<project-ref>.supabase.co ./gradlew :server:run   # API on http://localhost:8080
./gradlew :composeApp:wasmJsBrowserDevelopmentRun                      # web app on http://localhost:3000
./gradlew :androidApp:installDebug                                     # Android device or emulator
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64              # iOS framework, then run iosApp from Xcode
```

With only `SUPABASE_URL` the server plays the 200 clips bundled in its jar and needs no database or bucket.
Where the app finds the API: `AppConfig.apiBaseUrl` (`localhost:8080`, or `10.0.2.2:8080` from the Android emulator; a physical phone needs your computer's LAN address there).

## Optional: scoring on your machine

Listen & repeat scores a learner's recording with speech recognition. Production has it built into the server image, so this is only for trying scoring locally. The server runs [whisper.cpp](https://github.com/ggml-org/whisper.cpp) (free, offline). Without it the API still starts and plays clips, but scoring answers 503.

```sh
brew install whisper-cpp
mkdir -p ~/.examelon && curl -L -o ~/.examelon/ggml-base.en.bin \
  https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en.bin
SUPABASE_URL=https://<project-ref>.supabase.co WHISPER_MODEL=$HOME/.examelon/ggml-base.en.bin ./gradlew :server:run
```

`WHISPER_CLI` overrides the executable name when it is not `whisper-cli` on your PATH.

## Against a real database and bucket

To use a real database and bucket instead of the bundled clips, set `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` and `R2_PUBLIC_BASE_URL`. `DATABASE_URL` and `R2_PUBLIC_BASE_URL` go together: with only one, the server refuses to start. Where to get each value: [environment-setup.md](environment-setup.md#settings-reference). The admin dashboard additionally needs real Supabase Auth and R2 write keys, see [Admin dashboard](operations.md#admin-dashboard).

## Tests

```sh
./gradlew :server:test :shared:allTests
```

The server tests run on an in-memory database with fake storage and a fake Supabase Auth, so they need no accounts. The dashboard tests include a harness that serves the real page for driving it in a browser: see `dashboardHarness` in `AdminTest.kt`.
