# Environment setup

Everything needed to build an Examelon environment (production, or a dev copy) from nothing: the settings and where each value comes from, the accounts and servers to create, the first deploy and loading the catalog. Day-to-day use is in [operations.md](operations.md); running code on your machine is in [local-development.md](local-development.md).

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
| `CORS_ORIGINS` | variable | web app calling the API | Origins of the web app, comma separated, e.g. `https://examelon.app` |
| `API_DOMAIN` | variable, optional | Caddy and `PUBLIC_ORIGIN` | Defaults to `api.examelon.app` |
| `ADMIN_EMAILS` | variable | dashboard | Comma-separated admin e-mails |
| `SUPABASE_ANON_KEY` | variable | dashboard | Project Settings → API Keys → **Publishable key** (public by design) |
| `R2_ACCOUNT_ID` | variable | dashboard, loader | Cloudflare → R2 → overview → Account ID |
| `R2_BUCKET` | variable | dashboard, loader | Bucket name: lowercase letters, digits, hyphens only (anything else is refused) |
| `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` | **secrets** | dashboard, loader | R2 API token (below). Shown once |
| `REVENUECAT_WEBHOOK_SECRET` | **secret**, optional | payments | A long random string (24 characters or more) that you also type into RevenueCat as the webhook's Authorization header, `Bearer <the string>`. Without it the webhook does not exist. See `payments.md` |
| `REVENUECAT_ENTITLEMENT` | variable, optional | payments | The entitlement id in RevenueCat that means Premium. Defaults to `premium` |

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
6. Authentication → URL Configuration: **Site URL** `https://examelon.app`; **Redirect URLs** `https://examelon.app/**` and `http://localhost:3000/**`. Left at the default, confirmation links point at `localhost:3000`. The app also passes the redirect explicitly (`AppConfig.EMAIL_CONFIRMED_URL`), but the allowlist must contain it or Supabase falls back to the Site URL. A dev project uses its own values.
7. Authentication → SMTP Settings: turn on custom SMTP, see [Auth emails](#auth-emails). The built-in sender is limited to a few mails an hour.
8. Authentication → Emails → Templates: paste the files in `deploy/auth-emails/` (see its README).
9. Account deletion needs nothing to configure: migration `V5__delete_own_account.sql` (applied by the server's Flyway on the next deploy) creates the `public.delete_own_account()` function the app calls, executable only by signed-in users. It uses Supabase's default exposure of the `public` schema; if you removed it from *API → Exposed schemas*, put it back.
10. Password reset: the e-mail link opens `https://examelon.app/reset-password`, covered by the `https://examelon.app/**` redirect above. Keep the *Reset password* template (`deploy/auth-emails/recovery.html`) pushed.
11. Collect: Project URL, Publishable key, database password, and from *Connect → Session pooler* the host and the `postgres.<ref>` user.

Use the **session pooler** (port 5432). The direct host is IPv6-only and the VM has no IPv6; the transaction pooler (6543) breaks Flyway.

### 2. Cloudflare (domain and R2)

1. Put the domain on Cloudflare (nameservers). Enable R2 (needs a payment method; the free tier is enough).
2. R2 → Create bucket, e.g. `examelon-content` (location: automatic). Do **not** enable the `r2.dev` URL: it is rate-limited and not for production.
3. Bucket → Settings → Custom Domains → add `cdn.<domain>`. Wait for *Active*. This is what `R2_PUBLIC_BASE_URL` points at.
4. R2 → Manage API tokens → Create API token: permission **Object Read & Write**, scope **this bucket only**. Copy the *Access Key ID* and *Secret Access Key* (shown once; ignore the "Token value"). The Account ID is on the R2 overview.
5. Bucket → Settings → CORS policy allowing `GET`/`HEAD` from the web app's origin (`https://examelon.app`). **Needed for pictures** (TOEIC Part 1): the web app downloads them with `fetch`, and the browser blocks that without the policy; the mobile apps do not need it. A plain `<audio>` tag does not need it either.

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
6. **The shared proxy** (once per VM). One Caddy on 80/443 serves every app on the server; each app's deploy adds its own site file to `~/proxy/sites/` and reloads it. From the repository on your machine:
   ```sh
   scp -r deploy/proxy ubuntu@<ip>:proxy
   ssh ubuntu@<ip> 'mkdir -p proxy/sites && cd proxy && docker compose up -d'
   ```
   It starts with no sites (a warning about an empty import is expected). The deploy refuses to run until it is up. Another app on the same VM joins the external `proxy` network under a unique alias and adds its own `~/proxy/sites/<app>.caddy`.
7. Check from your machine before the first deploy: `ssh ubuntu@<ip>` works; `dig +short api.<domain>` returns the IP; `nc -vz <ip> 80` says *refused* (nothing listens yet) and not *timed out*. A timeout means a firewall layer is still closed: the security list, or the iptables order.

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

### Web app (examelon.app)

The web build is published to Cloudflare as a **Worker with static assets** (no code; Cloudflare now folds Pages into Workers) by the `deploy-web` job in `app.yml`, on every merge to `main` that touches client code.

1. Cloudflare → My Profile → API Tokens → Create token from the *Edit Cloudflare Workers* template, limited to your account.
2. GitHub → Settings → Environments → `production`: secrets `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID` (dashboard sidebar or the URL) and variable `CLOUDFLARE_WORKER_NAME` = `examelon-web`. Until all three exist the job skips itself.
3. Run the App workflow once (Actions → App → Run workflow) so the Worker `examelon-web` exists. Do **not** create it from the dashboard's "Create Worker" wizard.
4. Cloudflare → Workers & Pages → `examelon-web` → Settings → Domains & Routes → Add → Custom domain: `examelon.app`, then `www.examelon.app`. Then Rules → Redirect Rules: `www.examelon.app/*` to `https://examelon.app/${1}`, status 301.
5. Set `CORS_ORIGINS=https://examelon.app` and redeploy the backend, or the web app cannot call the API.

`/confirmed` (the page Supabase's confirmation link opens) and `/email/logo.png` (used by the emails) are plain files in the same build.

### Auth emails

Verification and reset mails come from Supabase. To send from `noreply@examelon.app` with real deliverability:

1. Create a [Resend](https://resend.com) account (free tier), Domains → add `examelon.app`, and add the SPF, DKIM and MX records it shows in Cloudflare DNS (set them to *DNS only*, not proxied). Wait for *Verified*.
2. Resend → API Keys → create one with *Sending access*.
3. Supabase → Authentication → SMTP Settings: enable custom SMTP. Host `smtp.resend.com`, port `465`, user `resend`, password the API key, sender `noreply@examelon.app`, sender name `Examelon`.
4. Authentication → Rate Limits: raise *emails sent per hour* to something sensible (30).
5. Test: sign up with a fresh address and check the link opens `https://examelon.app/confirmed`.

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
docker compose exec -T api java -cp /app/examelon-server.jar app.examelon.server.tools.MigrateAudioKt --dry-run   # list only
docker compose exec -T api java -cp /app/examelon-server.jar app.examelon.server.tools.MigrateAudioKt             # upload and record (about 5 minutes)
```

Then make the server read it: Actions → Backend → Run workflow, or `docker compose restart api`, or wait for the 5-minute refresh. Check:

```sh
curl https://api.<domain>/v1/listen-repeat/clips | head -c 200      # "audioUrl":"https://cdn.<domain>/listen-repeat/audio/..."
curl -I https://cdn.<domain>/listen-repeat/audio/lr-001.mp3         # 200, audio/mpeg, immutable cache
```

From a development machine, with the same variables exported: `./gradlew :server:migrateAudio [-PdryRun]`.

**Bigger sets.** To load clips kept in a folder (`clips.json` and `audio/<id>.mp3`, for example the 2,256 built by `tools/listen-repeat`), add `--dir FOLDER` to the command, or `-Pdir=FOLDER` to the Gradle task. On the server, copy the folder in first and mount it into the container (or run the Gradle task from your machine). Ids already in the table are updated, new ones added.

After this the dashboard is how you add, edit or remove clips. Provenance of the data: `server/data/src/main/resources/listen-repeat/README.md`.
