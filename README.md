# Examelon

One app that adapts to every English exam. Kotlin Multiplatform monorepo: Android, iOS, web and a Ktor backend.

Product definition and requirements: [docs/README.md](docs/README.md). This file covers how to run, configure, deploy and rebuild everything that exists.

**Contents**
[Layout](#layout) ·
[Run it locally](#run-it-locally) ·
[How the pieces fit](#how-the-pieces-fit) ·
[Settings reference](#settings-reference) ·
[Set up an environment from scratch](#set-up-an-environment-from-scratch) ·
[Load the catalog](#load-the-catalog) ·
[Admin dashboard](#admin-dashboard) ·
[Operations](#operations) ·
[Troubleshooting](#troubleshooting)

## Layout

| Path | What |
| --- | --- |
| `shared/` | KMP module: domain models, validation, objective scoring, API types. Used by the apps **and** the server. |
| `composeApp/` | Compose Multiplatform UI shared by Android, iOS and web |
| `androidApp/`, `iosApp/` | Platform entry points (iOS is a SwiftUI host for the Compose UI) |
| `server/` | Ktor backend, including the admin dashboard (`resources/admin`) and the database migrations (`resources/db`) |
| `deploy/` | Dockerfile, Compose file, Caddyfile and `.env.example` of the production server |
| `design-system/` | Tokens, components, screens, logos, app icons. Start at `design-system/CLAUDE.md` |
| `docs/` | Product context pack |

CI: `app.yml` builds and tests the clients, `backend.yml` tests the server and, on `main`, deploys it. Each runs only when its paths change.

## Run it locally

Requirements: JDK 17+, Android SDK (compileSdk 37), full Xcode for iOS.

```sh
SUPABASE_URL=https://<project-ref>.supabase.co ./gradlew :server:run   # API on http://localhost:8080
./gradlew :composeApp:wasmJsBrowserDevelopmentRun                      # web app on http://localhost:3000
./gradlew :androidApp:installDebug                                     # Android device or emulator
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64              # iOS framework, then run iosApp from Xcode
./gradlew :server:test :shared:allTests                                # tests
```

With only `SUPABASE_URL` the server plays the 200 clips bundled in its jar and needs no database or bucket.
Where the app finds the API: `AppConfig.apiBaseUrl` (`localhost:8080`, or `10.0.2.2:8080` from the Android emulator; a physical phone needs your computer's LAN address there).

**Scoring needs speech recognition.** The server runs [whisper.cpp](https://github.com/ggml-org/whisper.cpp) (free, offline). Without it the API still starts and plays clips, but scoring answers 503.

```sh
brew install whisper-cpp
mkdir -p ~/.examelon && curl -L -o ~/.examelon/ggml-base.en.bin \
  https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en.bin
SUPABASE_URL=https://<project-ref>.supabase.co WHISPER_MODEL=$HOME/.examelon/ggml-base.en.bin ./gradlew :server:run
```

`WHISPER_CLI` overrides the executable name when it is not `whisper-cli` on your PATH.

To run against a real database and bucket instead of the bundled clips, add `DATABASE_URL`, `DATABASE_USER`, `DATABASE_PASSWORD` and `R2_PUBLIC_BASE_URL` (both groups together, or neither: the server refuses to start with only one). The admin dashboard additionally needs real Supabase Auth and R2 write keys, see [Admin dashboard](#admin-dashboard).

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

## Settings reference

The server reads plain environment variables. In production CI writes them to `~/examelon/.env` on every deploy from the GitHub environment **`production`** (Settings → Environments → production): *Variables* for plain values, *Secrets* for the rest. Never edit that file by hand: put extras in `~/examelon/.env.local`, which Compose also reads and deploys never touch.

### Server

| Name | GitHub | Needed for | Where to get it |
| --- | --- | --- | --- |
| `SUPABASE_URL` | variable | everything | Supabase → Project Settings → API → Project URL (`https://<ref>.supabase.co`) |
| `DATABASE_URL` | variable | catalog in Postgres | Supabase → Connect → **Session pooler** → JDBC: `jdbc:postgresql://aws-0-<region>.pooler.supabase.com:5432/postgres?sslmode=require` |
| `DATABASE_USER` | variable | idem | `postgres.<ref>` (the pooler's form; plain `postgres` only works on the direct host) |
| `DATABASE_PASSWORD` | **secret** | idem | The password set when the project was created; reset it in Project Settings → Database. No `'` or newlines |
| `R2_PUBLIC_BASE_URL` | variable | audio URLs for the apps | The bucket's custom domain, e.g. `https://cdn.examelon.app` |
| `CORS_ORIGINS` | variable | web app calling the API | Origins of the web app, comma separated, e.g. `https://app.examelon.app` |
| `API_DOMAIN` | variable, optional | Caddy and `PUBLIC_ORIGIN` | Defaults to `api.examelon.app` |
| `ADMIN_EMAILS` | variable | dashboard | Comma-separated admin e-mails |
| `SUPABASE_ANON_KEY` | variable | dashboard | Project Settings → API Keys → **Publishable key** (public by design) |
| `R2_ACCOUNT_ID` | variable | dashboard, loader | Cloudflare → R2 → overview → Account ID |
| `R2_BUCKET` | variable | dashboard, loader | Bucket name: lowercase letters, digits, hyphens only (anything else is refused) |
| `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` | **secrets** | dashboard, loader | R2 API token (below). Shown once |

Rules the server enforces at startup:
- `DATABASE_URL` and `R2_PUBLIC_BASE_URL` go together. Neither set: bundled clips. Both set: database and CDN.
- The dashboard exists (otherwise its routes return 404) only when `ADMIN_EMAILS`, `SUPABASE_ANON_KEY`, the four `R2_*` and the database settings are all present. The deploy refuses a half-set group.
- Values cannot contain a single quote or a newline (the deploy writes them single-quoted).

Set automatically, do not define: `PUBLIC_ORIGIN` (from `API_DOMAIN`; lets the server accept its own origin in CORS), `GIT_SHA` (build argument), `WHISPER_MODEL`/`WHISPER_CLI` (baked into the image), `PORT` (8080).

### Deploy (secrets in the same environment)

| Name | Value |
| --- | --- |
| `DEPLOY_HOST` | `api.<domain>` or the VM's reserved IP |
| `DEPLOY_USER` | `ubuntu` |
| `DEPLOY_SSH_KEY` | Private half of a key made only for this (below) |
| `DEPLOY_KNOWN_HOSTS` | `ssh-keyscan -t ed25519 <host>` output, with `<host>` spelled exactly as in `DEPLOY_HOST` |

### Apps

Public values compiled into the app (`composeApp/.../AppConfig.kt`): `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY` and `apiBaseUrl`. They are not secrets, but they are constants: pointing a build at another environment means editing them (there is no per-environment switch yet). Never put a `sb_secret_` or `service_role` key there.

## Set up an environment from scratch

Order matters: each step uses what the previous one produced. Keep a scratch list of the values you collect; the [Settings reference](#settings-reference) says where each goes.

### 1. Supabase

1. Create a project. Choose the region closest to the VM and set a strong **database password**.
2. **Create the admin user before anything else**: Authentication → Users → Add user, an address from `ADMIN_EMAILS`, a long password, *Auto confirm user*. Doing it first matters: nobody can register that address afterwards, and the dashboard refuses accounts whose e-mail is not confirmed. Public sign-up stays on, the app needs it.
3. Authentication → Multi-Factor: **TOTP** must be enabled.
4. Authentication → Providers → Email: keep *Minimum password length* in line with `MIN_PASSWORD_LENGTH` in `shared/.../auth/Credentials.kt`.
5. Project Settings → JWT Keys: the project must use asymmetric signing keys (the default on new projects). Check that `https://<ref>.supabase.co/auth/v1/.well-known/jwks.json` lists at least one key: the server verifies tokens against it.
6. Collect: Project URL, Publishable key, database password, and from *Connect → Session pooler* the host and the `postgres.<ref>` user.

Use the **session pooler** (port 5432). The direct host is IPv6-only and the VM has no IPv6; the transaction pooler (6543) breaks Flyway.

### 2. Cloudflare (domain and R2)

1. Put the domain on Cloudflare (nameservers). Enable R2 (needs a payment method; the free tier is enough).
2. R2 → Create bucket, e.g. `examelon-content` (location: automatic). Do **not** enable the `r2.dev` URL: it is rate-limited and not for production.
3. Bucket → Settings → Custom Domains → add `cdn.<domain>`. Wait for *Active*. This is what `R2_PUBLIC_BASE_URL` points at.
4. R2 → Manage API tokens → Create API token: permission **Object Read & Write**, scope **this bucket only**. Copy the *Access Key ID* and *Secret Access Key* (shown once; ignore the "Token value"). The Account ID is on the R2 overview.
5. Only if the web app will `fetch` audio from the CDN: bucket → Settings → CORS policy allowing `GET`/`HEAD` from the web app's origin. A plain `<audio>` tag does not need it.

### 3. Oracle Cloud VM

The Always Free ARM shape is enough: `VM.Standard.A1.Flex` (the free tier allows 4 OCPUs and 24 GB in total across instances; 1 OCPU and 6 GB runs the API with Whisper, slowly). The image is **aarch64**, so CI builds for `linux/arm64`.

1. **Network** (Networking → Virtual cloud networks). A VCN made by hand is empty:
   - Create the VCN (`10.0.0.0/16`).
   - Internet gateway: create one.
   - Default route table: add a rule `0.0.0.0/0` → that internet gateway.
   - Public subnet (`10.0.0.0/24`, *Public*, default route table and security list).
   - Default security list, ingress rules: TCP **80** and **443** from `0.0.0.0/0` (port 22 is already there).
2. **Instance**: Ubuntu (aarch64), shape above, the public subnet, *assign a public IPv4*, and your SSH public key (`~/.ssh/id_ed25519.pub`, create it with `ssh-keygen -t ed25519` if you have none).
3. **Reserved IP**: Networking → Reserved public IPs → reserve one. Then the instance's VNIC → IPv4 address → edit → *No public IP*, save, edit again → *Reserved public IP* → pick it. The reserved IP is a new address; use it from here on.
4. **DNS** in Cloudflare: record `A` named `api` → the reserved IP, **proxy off** (grey cloud). Caddy gets its own certificate from Let's Encrypt, and the proxy interferes with that.
5. **On the VM** (`ssh ubuntu@<ip>`). The image blocks 80 and 443 in its own firewall even after the cloud rules allow them. The new rules must come *before* the final `REJECT`:
   ```sh
   sudo iptables -L INPUT -n --line-numbers                      # note the REJECT line (5 on a fresh VM)
   sudo iptables -I INPUT 5 -p tcp --dport 80  -m state --state NEW -j ACCEPT
   sudo iptables -I INPUT 5 -p tcp --dport 443 -m state --state NEW -j ACCEPT
   sudo apt-get update && sudo apt-get install -y iptables-persistent docker.io docker-compose-v2   # answer Yes to saving the current rules
   sudo netfilter-persistent save
   sudo usermod -aG docker ubuntu && sudo systemctl enable --now docker
   ```
6. Check from your machine before the first deploy: `ssh ubuntu@<ip>` works; `dig +short api.<domain>` returns the IP; `nc -vz <ip> 80` says *refused* (nothing listens yet) and not *timed out*. A timeout means a firewall layer is still closed: the security list, or the iptables order.

### 4. GitHub

1. Settings → Actions → General → Workflow permissions → **Read and write** (CI publishes the image to GHCR).
2. Settings → Environments → New environment **`production`**.
3. A key only CI uses, on your machine:
   ```sh
   ssh-keygen -t ed25519 -f deploy_key -N "" -C github-deploy
   ssh ubuntu@<ip> "cat >> ~/.ssh/authorized_keys" < deploy_key.pub
   ssh -i deploy_key ubuntu@<ip> 'echo ok'            # must print ok
   ssh-keyscan -t ed25519 <host>                      # the line for DEPLOY_KNOWN_HOSTS
   ```
   Paste `deploy_key` (the whole file, private key) into the `DEPLOY_SSH_KEY` secret, then delete both key files locally. To revoke later, remove the `github-deploy` line from `~/.ssh/authorized_keys`.
4. Fill the environment from the [Settings reference](#settings-reference): every variable and secret in the Server and Deploy tables. Start **without** `ADMIN_EMAILS` if you want the API up first; add it when the catalog is loaded.

### 5. First deploy

Merge to `main` (or Actions → Backend → Run workflow). The job tests, builds the jar and the arm64 image (the first run compiles whisper.cpp under emulation and takes a long time; layers are cached afterwards), pushes it to GHCR, copies the Compose files, writes `.env`, pulls and restarts, reloads Caddy and checks `/health`.

It fails early, before touching the server, when `SUPABASE_URL` is missing, when only one of `DATABASE_URL` / `R2_PUBLIC_BASE_URL` is set, when `ADMIN_EMAILS` is set without the rest of the dashboard settings, or when `R2_BUCKET` is not a valid name.

Check:

```sh
curl https://api.<domain>/health                          # {"status":"ok",...}
curl https://api.<domain>/v1/listen-repeat/filters        # accents and counts
curl -i https://api.<domain>/v1/me                        # 401: auth is on
```

With the database configured but empty, the server starts with an empty catalog and logs a warning: that is expected until you load it.

### 6. Load the catalog

[Load the catalog](#load-the-catalog), then turn on the dashboard.

### Making a second environment (dev)

Repeat steps 1–5 with its own names: a **separate Supabase project** (so tests never touch real users or data), a separate bucket with its own `cdn-dev.<domain>`, a VM (or the same VM with another directory and ports) and its own `api-dev.<domain>`. Keep the GitHub variable and secret *names* identical in a second environment called `development`.

What the repository does not do yet, so you have to add it:
- **Deploy to the second environment.** The deploy job is fixed to `environment: production`. Make it choose by branch, for example `environment: ${{ github.ref == 'refs/heads/main' && 'production' || 'development' }}`, run the job on pushes to a `develop` branch too, and the same job then reads that environment's host, variables and secrets.
- **Point the apps at it.** The Supabase URL, publishable key and API address are constants in `AppConfig.kt` (see [Apps](#apps)); a dev build needs different values there.

## Load the catalog

The 200 bundled clips (Mozilla Common Voice, CC0) are the seed. Loading uploads each MP3 to R2 with its metadata and records the clip in the database. It is safe to repeat: objects are overwritten with the same bytes and rows are updated.

On the server, inside the running container (it already has `DATABASE_*` and `R2_*`):

```sh
cd ~/examelon
docker compose exec -T api java -cp /app/examelon-server.jar app.examelon.server.storage.MigrateAudioKt --dry-run   # list only
docker compose exec -T api java -cp /app/examelon-server.jar app.examelon.server.storage.MigrateAudioKt             # upload and record (about 5 minutes)
```

Then make the server read it: Actions → Backend → Run workflow, or `docker compose restart api`, or wait for the 5-minute refresh. Check:

```sh
curl https://api.<domain>/v1/listen-repeat/clips | head -c 200      # "audioUrl":"https://cdn.<domain>/listen-repeat/audio/..."
curl -I https://cdn.<domain>/listen-repeat/audio/lr-001.mp3         # 200, audio/mpeg, immutable cache
```

From a development machine, with the same variables exported: `./gradlew :server:migrateAudio [-PdryRun]`.

After this the dashboard is how you add, edit or remove clips. Provenance of the data: `server/src/main/resources/listen-repeat/README.md`.

## Admin dashboard

`https://api.<domain>/admin`, served by the API. Hub of features; each feature page shows what it is doing (clips, accents, lengths, licenses, storage, rules) and manages its content. For listen & repeat: search, filter, play, edit, hide or show, upload several MP3s, replace audio, delete (the database row **and** the file in the bucket, after typing the id). Also a System page (database, storage, speech recognition, catalog) and an append-only audit log.

**Turn it on:** add `ADMIN_EMAILS`, `SUPABASE_ANON_KEY`, `R2_ACCOUNT_ID`, `R2_BUCKET` (variables) and `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` (secrets), then deploy. The log says `The admin dashboard is on for N admin(s)`.

**First sign-in:** e-mail and password of the admin user made in step 1, then a QR code: scan it with an authenticator app, type the 6 digits. From then on every sign-in asks for the code. (If the QR does not render, type the key shown under it into the app.)

**Protection:** only listed e-mails with a confirmed address, a password *and* a TOTP code (a token without the second factor opens nothing); `HttpOnly`, `SameSite=Strict` session cookies, ended after 30 minutes idle or 12 hours total, and revoked on sign-out; same-origin check plus a custom header on every write; 5 failed attempts per address or account lock sign-in for 15 minutes; strict Content-Security-Policy; uploads must parse as MP3 (duration read from the frames, 2 MB, 0.5–15 s) and duplicates are refused; the audit table cannot be updated or deleted, not even by the server's own role.

**Admins:** add or remove an address in `ADMIN_EMAILS` and redeploy; a removed admin loses access on their next request. A new admin also needs a confirmed Supabase user.

## Operations

| Task | How |
| --- | --- |
| Deploy | Merge to `main`, or Actions → Backend → Run workflow. Config changes (variables, secrets) apply on the next deploy |
| Logs | `ssh ubuntu@<host> 'cd examelon && docker compose logs -f api'` |
| Roll back | Re-run the deploy of an earlier commit, or on the VM `API_IMAGE=ghcr.io/<owner>/examelon-api:<sha> docker compose up -d` |
| Reload Caddy by hand | `docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile` (deploys already do this) |
| Rotate the R2 token | Create a new token, update the two secrets, redeploy, revoke the old one in Cloudflare |
| Change the database password | Supabase → Project Settings → Database, update `DATABASE_PASSWORD`, redeploy |
| Resize the VM | Edit the instance shape in Oracle; no rebuild |
| Retire a clip without deleting | Dashboard → Hide |

Containers restart on their own after a reboot, and the VM keeps nothing irreplaceable: the data is in Supabase and R2, the config in GitHub.

## Troubleshooting

| Symptom | Cause and fix |
| --- | --- |
| `/admin` is a blank page | The browser sends `Origin` for the page's own script and the server answered 403 because it did not know its own origin. `PUBLIC_ORIGIN` fixes it; CI writes it from `API_DOMAIN`. Check the variable and redeploy |
| `/admin` returns 404 | The dashboard is off: a setting is missing. `docker compose logs api` says which (`The admin dashboard is off: missing ...`) |
| "Wrong e-mail or password" for a correct password | The user does not exist, its e-mail is not confirmed, or it is not in `ADMIN_EMAILS`. The page gives the same answer for all three on purpose |
| QR code is a broken image | Fixed in the current dashboard. Supabase returns raw SVG, the page wraps it. Use the typed key under the QR meanwhile |
| System: "File storage ... Cannot reach / Access denied" | `R2_BUCKET` is not exactly the bucket name (a stray `)` once caused this), or the token lacks Object Read & Write on that bucket. Test from the VM with the real keys: `curl --aws-sigv4 "aws:amz:auto:s3" --user "$R2_ACCESS_KEY_ID:$R2_SECRET_ACCESS_KEY" -I https://$R2_ACCOUNT_ID.r2.cloudflarestorage.com/$R2_BUCKET` |
| Port 80/443 times out | Cloud security list or the VM's iptables is closed (see step 3). *Refused* means the network is fine and nothing listens yet |
| A Caddyfile change (headers, upload limit) has no effect | Caddy keeps the old config until reloaded. Deploys do it; by hand: `docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile` |
| Server fails to start, "DATABASE_URL is set but R2_PUBLIC_BASE_URL is not" | Set both or neither |
| Flyway or connection errors on start | `DATABASE_URL` is the direct host (IPv6 only) or the transaction pooler (6543). Use the session pooler, port 5432, user `postgres.<ref>` |
| Deploy fails at "Write server settings" | The message names the variable: missing `SUPABASE_URL`, a partial group, an invalid `R2_BUCKET`, or a value with a quote or newline. It fails before touching the server |
| Deploy fails at "Build and push image" | `repository name must be lowercase` means the image name was uppercased (handled); `unauthorized` means Workflow permissions are not Read and write |
| `/v1/listen-repeat/clips` shows `"audioUrl":null` | The server is on the bundled clips: `DATABASE_URL` and `R2_PUBLIC_BASE_URL` are not set |
| Scoring answers 503 | Whisper is not configured (local runs: set `WHISPER_MODEL`). In the image it is built in, so check the System page |
| Scoring is slow | Whisper runs on the VM's CPU. Give the instance more OCPUs |
