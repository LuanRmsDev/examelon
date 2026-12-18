# Examelon

One app that adapts to every English exam. Kotlin Multiplatform monorepo: Android, iOS, web and a Ktor backend.

Product definition and requirements: [docs/README.md](docs/README.md). Engineering guides (run, build an environment, operate) are listed below.

## Layout

| Path | What |
| --- | --- |
| `shared/` | KMP module: domain models, validation, objective scoring, API types. Used by the apps **and** the server. |
| `composeApp/` | Compose Multiplatform UI shared by Android, iOS and web |
| `androidApp/`, `iosApp/` | Platform entry points (iOS is a SwiftUI host for the Compose UI) |
| `server/` | Ktor backend, including the admin dashboard (`resources/admin`) and the database migrations (`resources/db`) |
| `deploy/` | Dockerfile, Compose file, Caddy site file and `.env.example` of the production server; `deploy/proxy/` is the server's shared Caddy, set up once by hand |
| `design-system/` | Tokens, components, screens, logos, app icons. Start at `design-system/CLAUDE.md` |
| `docs/` | Product context pack, and the engineering guides in `docs/engineering/` |

CI: `app.yml` builds and tests the clients, `backend.yml` tests the server and, on `main`, deploys it. Each runs only when its paths change.

## Quick start

```sh
SUPABASE_URL=https://<project-ref>.supabase.co ./gradlew :server:run   # API on http://localhost:8080
./gradlew :composeApp:wasmJsBrowserDevelopmentRun                      # web app on http://localhost:3000
./gradlew :server:test :shared:allTests                                # tests
```

With only `SUPABASE_URL` the server plays the 200 clips bundled in its jar and needs no database or bucket. Android, iOS, scoring with Whisper and running against a real database: [local-development.md](docs/engineering/local-development.md).

## How the pieces fit

```
apps (Android, iOS, web) ──HTTPS──▶ api.<domain>  Caddy ─▶ Ktor server (Docker, Oracle Cloud VM)
   │                                                          │      │        │
   │ sign in                                                  │      │        └─ whisper.cpp (in the same container)
   ▼                                                          ▼      ▼
Supabase Auth ◀── verifies tokens (public keys) ──────────────┘   Supabase Postgres  (clips, audit log)
                                                                  Cloudflare R2 ◀── writes (dashboard, loader)
apps ◀── audio over HTTPS ── cdn.<domain>  (R2 custom domain, public read) ──────────┘
```

- **Auth:** Supabase. The server holds no Supabase secret: it checks access tokens against the project's public signing keys.
- **Catalog:** the `clips` table in Postgres (schema by Flyway, applied on server start). Audio files live in R2 and apps play them straight from the CDN.
- **Recordings:** a learner's recording is scored in memory/temp file and discarded. Nothing is stored.
- **Only the server writes to R2.** The public bucket is read-only to everyone else.

## Guides

| Guide | Read it to |
| --- | --- |
| [Local development](docs/engineering/local-development.md) | Run the server and the apps on your machine, try scoring, run the tests |
| [Ads](docs/engineering/ads.md) | The ad foundation (AdMob in the apps, AdSense on the web): rules per platform, switched off, and what to do before turning one on |
| [Payments](docs/engineering/payments.md) | How Premium is bought and recorded (RevenueCat webhook, the paywall), what is built, and the accounts and steps to switch it on |
| [Environment setup](docs/engineering/environment-setup.md) | Build an environment from scratch: every setting and where its value comes from, Supabase, Cloudflare R2, the Oracle VM, GitHub, first deploy, loading the catalog, a dev copy |
| [Operations](docs/engineering/operations.md) | Use the admin dashboard, deploy, read logs, roll back, rotate keys, fix problems |
| [Security review](docs/engineering/security-review.md) | See what was checked on the backend, what is fixed, what is open, and what to verify in the dashboards |
| [Product docs](docs/README.md) | What Examelon is and must do |
| [Design system](design-system/CLAUDE.md) | Tokens, components, screens, logos and icons the UI is built from |
| [`deploy/`](deploy) | The production server's Dockerfile, Compose file and Caddyfile (read by CI) |
