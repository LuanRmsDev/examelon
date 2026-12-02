# Listening content tools

Content is authored as text in `content/listening/<name>/listening.json`: recordings (transcript lines, accent, level), their questions with keys, explanations and evidence lines, and the tests that order them. `./gradlew :server:test` runs the quality gate on every folder there (`ListeningBundleTest`).

1. **Make the recordings.** `python3 build_sample_audio.py ../../content/listening/sample OUT_DIR` speaks every transcript line, joins them into one file per recording, and writes `OUT_DIR/listening.json` with the line timings, durations and evidence spans, and `OUT_DIR/audio/`.
   **Development only:** it uses the macOS voices (`say`, `afconvert`), which cannot be shipped in a product. The production step (open-source TTS, human review) is Phase 3 of `docs/11-listening-plan.md`. Keep `OUT_DIR` outside the repository.
2. **Check it.** `./gradlew :server:loadListening -Pdir=OUT_DIR -PdryRun` applies the strict gate (recordings, durations, timings) and lists what would be uploaded.
3. **Load it, in the dashboard.** `/admin/docs` → *Admin listening* → `POST /admin/api/listening/import` (attach `listening.json` as `bundle` and every file in `audio/` as `audio`), then publish the recordings and the tests. See `docs/engineering/operations.md`.
   **Or from a development machine.** `./gradlew :server:loadListening -Pdir=OUT_DIR` uploads the audio to R2 (`listening/audio/`) and saves passages, questions and tests as published. It needs the `R2_*` and `DATABASE_*` settings, like `:server:migrateAudio`, and is safe to run again.
