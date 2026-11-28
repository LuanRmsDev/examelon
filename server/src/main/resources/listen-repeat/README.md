# Listen & repeat clips

200 short English clips (1.5–5 s) with their transcripts in `clips.json`.

- **Source:** [Mozilla Common Voice 17.0](https://commonvoice.mozilla.org/en/datasets), English test split.
- **License:** [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) (public domain dedication). No attribution or permission needed.
- **Selection:** clips with a self-reported accent, at least 2 up-votes and 0 down-votes, 3+ words, plain-text sentence. Large accent groups are capped so smaller ones stay represented.
- **Accent labels** are what each speaker reported, mapped to a country or region.

## Where the audio and its metadata live

Production does not read this folder. These files are the source for the one-off migration and the fallback for local development and tests.

- **Audio:** the R2 bucket, `listen-repeat/audio/lr-001.mp3`, with `Cache-Control: public, max-age=31536000, immutable`. Never overwrite a clip with different audio; add a new id.
- **Catalog:** the `clips` table in the Supabase Postgres database (id, transcript, accent, length, word count, duration, `audio_key`, source, license, `active`). The server reads it at startup and builds the filters from it. To retire a clip, set `active = false`.
- **Object metadata:** each MP3 also carries `x-amz-meta-*` headers (`clip-id`, `skill`, `exercise`, `language`, `accent`, `length`, `word-count`, `duration-ms`, `text`, `source`, `source-clip`, `license`) so a file is self-describing. The table is the source of truth. Non-ASCII values are percent-encoded.

The schema is versioned with Flyway (`resources/db/migration`) and applied when the server or the migration starts. The `db/migration-postgres` scripts turn on row level security, so the Supabase anon key cannot read or write the table.

### Migrating

Needs `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_BUCKET`, `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD`. Use the direct connection or session pooler (port 5432), not the transaction pooler (6543), which Flyway cannot use.

```sh
./gradlew :server:migrateAudio -PdryRun   # list what would be uploaded
./gradlew :server:migrateAudio            # upload the 200 clips and record them
```

Then run the server with the same `DATABASE_*` settings and `R2_PUBLIC_BASE_URL=https://cdn.examelon.app`. Once the app plays from the CDN, the `audio/` folder here can be deleted.
