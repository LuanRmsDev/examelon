# Deploying the server

One VM (Oracle Cloud, Ubuntu, Docker) runs two containers: the Ktor API and Caddy, which serves HTTPS for `api.examelon.app`.

Nothing is built on a laptop. Every push to `main` that touches the backend runs `.github/workflows/backend.yml`:

1. **build**: tests and builds `examelon-server.jar`.
2. **deploy** (environment `production`): builds the arm64 image, pushes it to `ghcr.io/<owner>/examelon-api` tagged with the commit sha, copies `docker-compose.yml` and `Caddyfile` to the VM, pulls the image and restarts the API, then checks `/health`.

The first image build compiles whisper.cpp under emulation and takes a long time; the layer cache makes later runs fast. You can also start a deploy by hand from the Actions tab (Run workflow).

## One-time setup

**On the VM**
1. Docker and Compose installed, ports 80 and 443 open in the cloud security list and in iptables.
2. DNS: an `A` record `api` to the reserved IP, Cloudflare proxy off.
3. A deploy-only SSH key. On your machine: `ssh-keygen -t ed25519 -f deploy_key -N "" -C github-deploy`, append `deploy_key.pub` to `~/.ssh/authorized_keys` on the VM, and delete both local files once the secret below is saved.

**On GitHub** (Settings → Environments → `production`)

Secrets (write-only, keep the originals in a password manager):

| Secret | Value |
| --- | --- |
| `DEPLOY_HOST` | `api.examelon.app` or the reserved IP |
| `DEPLOY_USER` | `ubuntu` |
| `DEPLOY_SSH_KEY` | the private key (`deploy_key`) |
| `DEPLOY_KNOWN_HOSTS` | output of `ssh-keyscan -t ed25519 <host>`, host spelled as in `DEPLOY_HOST` |
| `DATABASE_PASSWORD` | the Supabase database password (leave unset until the catalog is in Postgres) |

Variables (plain values, see `.env.example`):

| Variable | Notes |
| --- | --- |
| `SUPABASE_URL` | required; the deploy stops without it |
| `API_DOMAIN` | optional, defaults to `api.examelon.app` |
| `CORS_ORIGINS` | origins of the web app, comma separated |
| `DATABASE_URL`, `DATABASE_USER` | Supabase **session pooler** (port 5432, user `postgres.<ref>`); the VM has no IPv6, so the direct host does not work |
| `R2_PUBLIC_BASE_URL` | `https://cdn.examelon.app` |

Set `DATABASE_URL` and `R2_PUBLIC_BASE_URL` together or not at all. Without them the server serves the 200 clips bundled in the jar. Values cannot contain a single quote or a newline.

Then, to let the workflow push the image: Settings → Actions → General → Workflow permissions → *Read and write permissions*.

## Admin dashboard

`https://api.examelon.app/admin` is served by the API itself. It is **off** (the routes do not exist) until every setting below is present; the deploy refuses a half-configured set.

What it does: pick a feature, see how it is doing (clips, accents, lengths, storage, rules), and manage its content. For listen & repeat that means searching, editing, hiding, uploading, replacing audio and deleting clips (the row **and** the file in the bucket). It also shows system health and an audit log.

**Settings** (Environment `production`)

| Name | Kind | Value |
| --- | --- | --- |
| `ADMIN_EMAILS` | variable | comma-separated e-mails allowed in |
| `SUPABASE_ANON_KEY` | variable | the project's anon / publishable key (Settings → API). It is public by design; the dashboard uses it to talk to Supabase Auth |
| `R2_ACCOUNT_ID`, `R2_BUCKET` | variables | as in the Cloudflare console |
| `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` | **secrets** | an R2 API token with *Object Read & Write*, limited to the bucket |

**One-time setup in Supabase**
1. Authentication → Users → *Add user*, with an e-mail from `ADMIN_EMAILS`, a long password and *Auto confirm user*. The dashboard refuses accounts whose e-mail is not confirmed.
2. Authentication → Sign In / Providers: turn off *Allow new users to sign up* if the app does not need public sign-up, so nobody can register an admin e-mail first.
3. Authentication → Multi-Factor: TOTP must be enabled.
4. The first sign-in shows a QR code. Scan it with an authenticator app and enter the code; from then on every sign-in asks for the code.

**How it is protected**
- Only e-mails in `ADMIN_EMAILS`, with a confirmed e-mail, a password **and** a TOTP code (`aal2`). A token without the second factor opens nothing.
- Sessions live in `HttpOnly`, `Secure`, `SameSite=Strict` cookies, end after 30 minutes without use or 12 hours in total, and signing out revokes them at once.
- Every write needs a same-origin request carrying a custom header; cross-site pages cannot send it.
- Five failed attempts per address or account lock sign-in for 15 minutes.
- Pages are served with a strict Content-Security-Policy (no inline scripts, no framing) and `no-store`.
- Uploads must be real MP3 files (checked by reading the frames), at most 2 MB and 15 s, and duplicates are refused.
- Every action is written to `admin_audit_log`, which Postgres refuses to update or delete.
- Deleting a clip needs its id typed back.

To add an admin: add the e-mail to `ADMIN_EMAILS`, create the user in Supabase, redeploy. To remove one: take the e-mail out and redeploy; any open session stops working at its next request.

## Settings on the server

Every deploy rewrites `~/examelon/.env` from the GitHub environment, so never edit that file by hand. Put anything that should survive a deploy in `~/examelon/.env.local` instead (Compose reads it too, and it is optional). Use it for the R2 write keys while you run the one-time migration, then delete them:

```
R2_ACCOUNT_ID=...
R2_ACCESS_KEY_ID=...
R2_SECRET_ACCESS_KEY=...
R2_BUCKET=...
```

Changing a variable or secret takes effect on the next deploy (Actions → Backend → Run workflow).

## Operating

- Logs: `ssh ubuntu@api.examelon.app 'cd examelon && docker compose logs -f api'`.
- Roll back: re-run the deploy job of an earlier commit, or on the VM `API_IMAGE=ghcr.io/<owner>/examelon-api:<sha> docker compose up -d`.
- Containers restart on their own after a reboot.
- Whisper runs on the VM's CPU. Resize the instance if transcription feels slow.
