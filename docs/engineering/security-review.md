# Backend security review

Reviewed 2026-12-02 against `main` plus the listening admin import (branch `listening-admin-import`). Scope: the Ktor server, its database migrations, the deploy files, and the client settings that affect the server's safety. Method: read every route, the auth and admin code, all migrations, the Dockerfile, Compose and Caddy files, and the CI workflows; checked each against the rules in `server/CLAUDE.md` (OWASP API Top 10 and ASVS as the yardstick). Not a penetration test: nothing was run against production.

Keep this file current: add a row when you add a public route, a table, an upload, or a new external service.

## Summary

No critical or high issues found. The foundations are sound: tokens are verified against Supabase's public keys with issuer, audience and live-session checks; every query is parameterized; every public table has row level security; the admin dashboard requires password plus TOTP, same-origin writes, a strict CSP and an append-only audit log; uploads are validated by content and stored under server-generated keys.

Six lower-severity items were fixed in this change. Four medium/low items remain open and need a decision from you (marked **Open**), and a list of things that live outside the repository and need checking in the dashboards.

## Findings

| # | Severity | Finding | Status |
| --- | --- | --- | --- |
| 1 | Medium | **Web app had no security headers.** The session token is kept in `localStorage`, so a script injection would expose it. `examelon.app` was served with no HSTS, `X-Frame-Options`, `nosniff`, `Referrer-Policy` or `Permissions-Policy`. | **Fixed**: `composeApp/src/wasmJsMain/resources/_headers` (deployed by `deploy-web`). A Content-Security-Policy is still open, see #7. |
| 2 | Low | Recording upload read the whole body before checking its size (only Caddy's 2 MB limit protected it). | **Fixed**: bounded read in `ListenRepeatRoutes`, refused above 1 MB without analysing. Test added. |
| 3 | Low | CORS accepted `http://localhost:*` whenever `CORS_ORIGINS` was empty, including in production if the variable was ever lost. | **Fixed**: localhost is accepted only when no `PUBLIC_ORIGIN` is set (development). Tests added. |
| 4 | Low | No global error handler: malformed bodies and unexpected exceptions used Ktor's defaults, not our `ApiError` shape. | **Fixed**: `StatusPages` answers `{"error": ...}`, logs details server-side only. Test added. |
| 5 | Low | `flyway_schema_history` sits in `public` without row level security, so Supabase's REST API exposes it to the publishable key. Harmless content (migration names), but it is the one table the other migrations missed, and Supabase's Security Advisor flags it. | **Fixed** in `Database.migrate`, which enables row level security right after Flyway finishes (it cannot be a migration: Flyway holds the table open and the statement times out). Confirm in the Supabase Security Advisor after the next deploy. |
| 6 | Low | No automatic dependency updates. | **Fixed**: `.github/dependabot.yml` is back (Gradle, GitHub Actions, Docker, weekly). Turn on Dependabot security updates in the repository settings too. |
| 7 | Medium | **Open.** Web app has no Content-Security-Policy. Cannot be added blind: Compose Wasm needs `'wasm-unsafe-eval'` and may use inline styles, blobs and workers. | Add as `Content-Security-Policy-Report-Only` first, load the app on every screen with the browser console open, then enforce. Starting point: `default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; style-src 'self' 'unsafe-inline'; connect-src 'self' https://tqccgyfxxbafcuwyxtgz.supabase.co https://api.examelon.app https://cdn.examelon.app; media-src https://cdn.examelon.app blob:; img-src 'self' data: blob:; font-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'` |
| 8 | Medium (grows with stakes) | **Open.** Answer keys are obtainable in exam mode. `POST /v1/listening/questions/{id}/check` returns the key and explanation to any signed-in learner, whatever mode the test is in (60 a minute). An app modified by the learner could read every key during an exam-mode test. Today nothing depends on exam results, so the impact is only the learner's own score. | Becomes real with mock-test rankings, certificates or paid tiers. Fix then: the server records the attempt and its mode when it starts, and refuses `check` for an exam-mode attempt. |
| 9 | Low | **Open (accepted).** `JdbcSessionCheck` accepts a token when the database cannot be reached, so a signed-out or deleted account's token works for up to its remaining life (at most an hour) during a database outage. Documented in `docs/07-architecture.md`. | Keep, alert on the `Could not check the session` log line. |
| 10 | Low | **Open.** Public endpoints (`/v1/listen-repeat/filters`, `/clips`, audio redirect, `/health`) have no per-address limit; Caddy has no rate-limit module. They are cheap (in-memory catalog), so this is a nuisance risk, not a data risk. | Putting Cloudflare (free plan) in front of the API gives rate limiting, a WAF and DDoS cover. **If you do, configure Caddy `trusted_proxies` for Cloudflare's ranges**: otherwise every request appears to come from Cloudflare, the admin login limiter (keyed by address) would lock everyone out together, and `X-Forwarded-For` could be forged. |
| 11 | Low | **Open.** Container build trusts moving targets: base images by tag, the Whisper model downloaded from Hugging Face `main` with no checksum, `whisper.cpp` cloned by tag. GitHub Actions are pinned by tag, not commit. | Pin image digests, verify the model's SHA-256 in the Dockerfile (needs the real hash from a build you trust), and pin Actions by commit SHA (Dependabot keeps them current). |
| 12 | Info | Rate limiters and admin sessions are in memory: a restart clears them. Fine for one VM. They must move to a shared store before a second API instance is run. | None now. |
| 13 | Info | Recordings of unpublished listening content are on the public CDN under `listening/audio/<id>-<8 hex>.mp3`: not guessable, but not secret. Transcripts and keys are only in the database. | Do not upload confidential material before it is published. |
| 14 | Info | `replaysUsed` and `durationSec` in a submission come from the app. They never affect scoring. | **Fixed**: capped to sane bounds in `ListeningService.submit`. |
| 15 | Info | **Import token.** `LISTENING_IMPORT_TOKEN_SHA256` (optional) lets a script load listening content with `Authorization: Bearer`, without the password and authenticator code. Scope: only `POST /admin/api/listening/import` and the two listening status routes; the server keeps a SHA-256 hash and an expiry (default 30 days), compares in constant time, limits failed tries per address (shared with the sign-in limiter), and audits every use as actor `import-token`. A leaked token can publish or retire listening content until it expires, nothing else. | Keep the token in a mode-600 file, set a short `LISTENING_IMPORT_TOKEN_EXPIRES`, delete the secret when not needed. |
| 16 | Info | **Listening editor** (`/admin/api/listening/passages`, `/tests`: create, change, delete). Same guard as every dashboard write (admin session with second factor, same origin plus `X-Examelon-Admin`, audit entry per change); not reachable with the import token. One recording per request: audio checked by its bytes, up to 8 MB, key built from id and hash; ids matched against the strict pattern; text lengths capped in `ListeningBundle.problems`; a question id cannot be taken from another recording; deleting needs the id typed in `X-Confirm-Delete` and is refused while a test uses the item or learners have answered or taken it. Caddy allows 10 MB bodies on `/admin/api/listening/passages*`. | None. |

## Verified as sound

- **Authentication:** signature (ES256/RS256 from the project's JWKS, refresh limited to 10 a minute), issuer, audience, expiry (5 s leeway), `sub` present, anonymous tokens refused, session must exist in `auth.sessions`.
- **Authorization:** the only learner-owned data (`listening_attempts`) is written with the id from the verified token; there is no endpoint that reads an attempt back, so no object-level exposure. Admin routes all go through one gate (`call.admin`): `aal2` with TOTP, e-mail on `ADMIN_EMAILS`, live session with idle (30 min) and absolute (12 h) limits.
- **Admin hardening:** CSRF custom header plus Origin check, no CORS preflight granted for PATCH/PUT/DELETE, cookies `HttpOnly; Secure; SameSite=Strict; Path=/admin`, login throttled by address and by account (5 failures per 15 min), one answer for every refusal (no account enumeration), delete needs the id typed back, every change audited, audit log append-only by trigger and closed by RLS, dashboard JavaScript uses `textContent` only.
- **Injection:** every value is bound with `?`. The few dynamic SQL fragments (`ORDER BY`, table and column names, `IN (?,?,…)` placeholders) come from an enum or constants, never from a request. `LIKE` input is escaped.
- **Database:** RLS on in `V2`, `V4`, `V7` for all application tables. `delete_own_account` is `SECURITY DEFINER` with `search_path = ''`, checks `auth.uid()`, is revoked from `PUBLIC` and `anon`, and deletes learner rows in one transaction.
- **Uploads:** size limits at the proxy and in code, format checked by bytes (MP3 frames, `ftyp` box, RIFF/WAVE), file names matched against a strict pattern, storage keys built by the server (id plus content hash), fixed content types, whole import validated before anything is stored, rollback of uploaded files on failure.
- **Secrets:** none in the repository (`.gitignore` covers env files, keys and keystores; the only key in source is the publishable one, which is meant to be public). The server holds no Supabase service key. R2 keys are server-only. Error messages shown to admins contain no secrets.
- **Infrastructure:** API container is not published (only Caddy on 80/443), runs as a non-root user, Caddy sets HSTS and `nosniff`, hides the server header. Android: `allowBackup=false`, cleartext only in the debug manifest.
- **Answer keys:** never in the learner-facing types; covered by tests that assert no key, explanation or transcript appears before answering.

## Outside the repository: check these by hand

I could not inspect these from the code. Each is a common source of real incidents.

**Supabase (Authentication and Database):** email confirmation required; anonymous sign-ins disabled; password minimum length and leaked-password protection on; auth rate limits not raised; redirect URL allowlist contains only `examelon.app` URLs; the Security Advisor and Performance Advisor show no open warnings (after the next deploy); the publishable key is the only key in apps; the database password is not the one in any chat or file.
**Cloudflare R2:** the API token is scoped to the one bucket with object read/write only (not account admin); public access is read-only through `cdn.examelon.app`; no bucket-level CORS beyond what the web player needs.
**Oracle VM:** the security list allows only 80 and 443 to the world, SSH (22) restricted to your address or key-only with fail2ban; automatic OS security updates on; Docker socket not exposed.
**GitHub:** branch protection on `main` requiring the CI checks; the `production` environment requires approval, and holds the secrets; the deploy SSH key is deploy-only.
**Accounts:** MFA on GitHub, Supabase, Cloudflare, Oracle and the domain registrar.

## Open decisions for you

1. Add Cloudflare in front of the API (and set `trusted_proxies`)? Solves #10 and adds a WAF; costs a short setup.
2. When do mock tests get stakes? #8 must be done before then.
3. Put the web CSP in report-only now (#7)? Needs a few minutes of clicking through the web app.
