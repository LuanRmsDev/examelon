# Backend architecture and security rules

Ktor server, PostgreSQL (Supabase) with Flyway, Cloudflare R2, Supabase Auth for identity. Run and deploy: `../README.md` and `../docs/engineering/`. Read this before adding an endpoint, a table or an upload.

## Pattern: layered, ports and adapters, package by feature

This is the standard shape for a service this size: thin HTTP layer, a service layer holding the rules, repositories behind interfaces, and adapters for everything outside the process. It matches `../docs/07-architecture.md` (ports and adapters for AI providers).

```
HTTP request
   ▼
:server:feature:<x>   Ktor only: authenticate, parse, validate shape and size, call a service, map the result to a DTO and a status.
   ▼                  No SQL, no scoring, no business decisions.
:server:domain        The rules (services) and the interfaces they need (ports: `ListeningRepository`, `ObjectStore`,
   ▼                  `Transcriber`, `GoTrue`), in business terms. Plain Kotlin: no Ktor, JDBC or S3 on its classpath.
:server:data          Adapters: JDBC, R2, Supabase Auth over HTTP, whisper.cpp. Implements the ports. Owns the SQL migrations.
```

Dependency rule: arrows only point down, and **Gradle enforces it** because each module declares what it may see. A route cannot import a JDBC class (a feature does not depend on `data`), a service cannot import Ktor (`domain` does not depend on it), an adapter cannot import a route. Only `:server` (the app) sees everything and wires it together. Tests replace any port with a fake.

### Modules

| Module | What it is | Depends on |
| --- | --- | --- |
| `:server` (app) | `Application.kt`, `Wiring.kt` (the composition root), `tools/` (`MigrateAudio`, `LoadListening`), `logback.xml`, **all tests** | everything |
| `:server:core` | Pure Kotlin used by every module: `ApiError`, the domain exceptions, `AuthUser`, `SessionCheck` | `kotlinx-serialization` |
| `:server:platform` | Ktor plumbing shared by the route modules: the Supabase sign-in check (`SUPABASE_AUTH`, `authUser`), `RateLimiter` | core, Ktor |
| `:server:domain` | Per feature (`domain/<feature>/`): models, ports, services, the `*Admin` services. Also `domain/storage` (`ObjectStore`, key helpers) and `domain/admin` (admin DTOs, `AuditLog`, `GoTrue`) | core, shared |
| `:server:data` | `data/jdbc` (every `Jdbc*` class, `Database`, `JdbcSessionCheck`), `data/storage` (R2), `data/speech` (whisper), `data/auth` (`HttpGoTrue`). Resources: `db/migration`, `db/migration-postgres`, `listen-repeat/` | domain |
| `:server:feature:<x>` | `admin`, `billing`, `exercises`, `listening`, `listenrepeat`, `placement`, `plan`, `profile`, `results`, `speaking`: the `*Routes.kt` of one feature (the admin one also has the dashboard files in `src/main/resources/admin/`) | domain, platform |

Where does a new class go? A rule or a model: `domain/<feature>`. An interface the rule needs: beside it in `domain`. The code that talks to PostgreSQL, R2 or another service: `data`. An endpoint: its `feature` module. A new feature is a new `:server:feature:<name>` module (add it to `settings.gradle.kts` and to the app's dependencies) plus its folder in `domain`. A new table also adds a migration in `data` (see Security rules).

`domain` types are public (modules cannot see `internal`). Keep the surface small by putting helpers `private` in the file that uses them.

### Rules

1. **Routes stay thin.** If a route function needs more than parse → one service call → respond, move the rest into a service.
2. **API types come from `shared/`.** Never serialize a database row or an internal class to the client. Changes to a DTO are additive only: apps in the wild are older than the server.
3. **One error model.** Services throw a small set of domain exceptions (not found, invalid, conflict, forbidden). One `StatusPages` handler turns them into `ApiError(error)` JSON with the right status. Unknown exceptions are logged with a request id and answered as a fixed `500` message, never with exception text.
4. **Validate at the edge, enforce in the service.** The route checks size and shape; the service checks the business rule. Never trust a client for a score, a price, a role, or a user id.
5. **Configuration is environment variables, read once in `Wiring`/`main`, failing fast with a clear message when required settings are missing.** Features that need optional settings switch off visibly (see the admin dashboard), they do not half-start.
6. **Blocking work does not run on the request thread.** JDBC, S3 and whisper run in `Dispatchers.IO` (or a bounded semaphore like `scoringSlots`).
7. **Logs carry no secrets, tokens, passwords, answer keys or recordings, and no more personal data than needed** (user id, not e-mail, outside the admin audit log).
8. **Tests:** a route test with `testApplication` and fakes for every endpoint (auth required, validation, happy path, rate limit), repository tests on H2, services as plain unit tests. A new endpoint without a "401 without a token" test is not done.

## Security rules (checked on every change)

Based on the OWASP API Security Top 10 and ASVS. Tick each that applies before opening a pull request.

**Authentication and authorization**
- Every route is inside `authenticate(SUPABASE_AUTH)` or is explicitly listed as public in `../docs/engineering/security-review.md`. Default is closed.
- Authorization is object-level: the user id comes from the verified token (`call.authUser`), **never** from a path, query or body. A query that reads or writes a learner's data filters by that id.
- Token checks stay strict: signature against the project's public keys, issuer, audience, not anonymous, session still alive. The one deliberate exception (accept the token when the database is unreachable, `JdbcSessionCheck`) is recorded in the security review; do not copy the pattern.
- Admin endpoints require password **and** TOTP (`aal2`), an e-mail from `ADMIN_EMAILS`, a live session, same-origin plus the `X-Examelon-Admin` header on writes, and an audit log entry for every change. Adding an admin route means using `call.admin(d) { }` and `audit.record`.

**Input**
- SQL is always parameterized (`PreparedStatement` with `?`). Table, column and `ORDER BY` names in a query come from constants or an enum in the code, never from a request.
- Every body, list and string has a maximum size in code (the proxy limit in `deploy/Caddyfile` is a second line, not the first). Reject over-limit before reading the whole body.
- Uploads: check size, check the real format by its bytes (not the file name or the `Content-Type` header), generate the storage key on the server from ids and a hash (never from the client's file name), and store with a fixed content type.
- IDs from the client are matched against a strict pattern before use (`^[a-z0-9][a-z0-9-]{0,63}$`).

**Abuse and cost**
- Anything that costs CPU, money or writes rows has a per-account rate limit (`RateLimits`) and, if heavy, a concurrency limit. A public endpoint with no limit needs a reason written in the review document.
- Exam answers are scored on the server; the server never sends an answer key before the learner has answered.

**Data**
- Every table in `public` gets `ENABLE ROW LEVEL SECURITY` with no policies in a Postgres migration (`server/data/.../db/migration-postgres/`), in the next version after the table's. The two folders are one list to Flyway: a version number used in both stops the server from starting (`MigrationVersionsTest` checks it). Supabase exposes `public` through its REST API to the publishable key that ships in every app; RLS is what keeps the tables closed. The server connects as the table owner and bypasses RLS.
- A `SECURITY DEFINER` function sets `search_path = ''`, uses fully qualified names, checks `auth.uid()`, and is `REVOKE`d from `PUBLIC` and `anon` before it is granted to `authenticated`.
- Personal data of a learner is deleted by `delete_own_account` in the same transaction; a new table with a user id adds its delete there.
- Migrations are forward-only and never edited after they have run in production.

**Transport and browser**
- TLS ends at Caddy; the API container is only `expose`d on the Docker network, never published.
- The API sends `X-Content-Type-Options: nosniff` and HSTS (Caddy). The admin pages also send a strict CSP, `frame-ancestors 'none'`, `no-store` (`AdminSecurityHeaders`). Do not loosen the CSP for convenience; `'unsafe-inline'` exists only on `/admin/docs` for Swagger UI.
- CORS lists exact origins from `CORS_ORIGINS`. Localhost origins are accepted only when no `PUBLIC_ORIGIN` is configured (development).
- Admin cookies: `HttpOnly`, `Secure`, `SameSite=Strict`, path `/admin`.

**Secrets and supply chain**
- Secrets live in the GitHub `production` environment and `.env` on the server; never in the repository, a log, an error message or an image layer. `AppConfig` in the client holds only public values.
- The server holds **no** Supabase secret/service key. Keep it that way.
- Dependabot is enabled (`../.github/dependabot.yml`); security updates are merged promptly.
- The container runs as a non-root user.

**Admin dashboard front end** (`server/feature/admin/src/main/resources/admin/`): plain HTML, CSS and JavaScript. Text is inserted with `textContent` only, never `innerHTML`; no inline scripts or styles (the CSP forbids them); all calls go through the one `fetch` wrapper that adds the CSRF header; nothing is stored in `localStorage` except the theme.

## Known deviations and open items

Tracked with severity in `../docs/engineering/security-review.md`. Architecture deviations:

1. ~~Routes held business logic~~ **Done** for listening and list-and-repeat: `ListeningService` and `ListenRepeatService` hold the rules and the `*Routes.kt` files only translate HTTP. Copy this split.
2. ~~`ApiError` in `listenrepeat/`~~ **Done**: `:server:core` (`Errors.kt`) has `ApiError` and the domain exceptions (`NotFound`, `InvalidInput`, `ServerProblem`) that `StatusPages` maps to statuses.
3. ~~`admin/AdminRoutes.kt` was one 480-line file~~ **Done**: `AdminRoutes` (pages, headers), `AdminAuthRoutes`, `AdminDataRoutes`, `AdminCall` (cookies, CSRF, the `admin { }` guard) and `MultipartForms`.
4. ~~Admin services lived in `admin/`~~ **Done**: `ListenRepeatAdmin` is in `listenrepeat/`, `ListeningAdmin` in `listening/`. Still named `*Admin`, not yet behind repository ports of their own.
5. ~~No request id~~ **Done**: Ktor `CallId` sets `X-Request-Id` on every answer (a client's own id is kept only if short and plain) and the unhandled-error logs carry it. The `ApiError` body does not include it yet.
