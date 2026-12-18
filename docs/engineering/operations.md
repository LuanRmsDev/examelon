# Operations

Running an environment that already exists: the admin dashboard, routine tasks and fixing what goes wrong. Building one is in [environment-setup.md](environment-setup.md).

## Admin dashboard

`https://api.<domain>/admin`, served by the API. Hub of features; each feature page shows what it is doing (clips, accents, lengths, licenses, storage, rules) and manages its content. For listen & repeat: search, filter, play, edit, hide or show, upload several MP3s, replace audio, delete (the database row **and** the file in the bucket, after typing the id). Also a System page (database, storage, speech recognition, catalog) and an append-only audit log. **API docs** (Swagger UI, link in the top bar, `/admin/docs`) describe every endpoint and let you try them; the description lives in `server/src/main/resources/admin/openapi.yaml` and is edited by hand together with the routes, and it is only served to a signed-in admin.

**Turn it on:** add `ADMIN_EMAILS`, `SUPABASE_ANON_KEY`, `R2_ACCOUNT_ID`, `R2_BUCKET` (variables) and `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` (secrets), then deploy. The log says `The admin dashboard is on for N admin(s)`.

**First sign-in:** e-mail and password of the admin user made in [step 1](environment-setup.md#1-supabase), then a QR code: scan it with an authenticator app, type the 6 digits. From then on every sign-in asks for the code. (If the QR does not render, type the key shown under it into the app.)

**Protection:** only listed e-mails with a confirmed address, a password *and* a TOTP code (a token without the second factor opens nothing); `HttpOnly`, `SameSite=Strict` session cookies, ended after 30 minutes idle or 12 hours total, and revoked on sign-out; same-origin check plus a custom header on every write; 5 failed attempts per address or account lock sign-in for 15 minutes; strict Content-Security-Policy; uploads must parse as MP3 (duration read from the frames, 2 MB, 0.5–15 s) and duplicates are refused; the audit table cannot be updated or deleted, not even by the server's own role.

**Admins:** add or remove an address in `ADMIN_EMAILS` and redeploy; a removed admin loses access on their next request. A new admin also needs a confirmed Supabase user.

## Listening tests

Listening content is added through the admin API, not by running a loader with storage keys. Open `/admin/docs` while signed in to the dashboard, then in the **Admin listening** group:

1. **Import a folder:** `POST /admin/api/listening/import`. Attach `listening.json` as `bundle` and each recording as an `audio` part (how the folder is made: `tools/listening/README.md`). It is checked as a whole and stores nothing if anything is wrong; the answer lists what to fix. New content is a **draft**.
2. **Publish:** `PATCH /admin/api/listening/passages/{id}/status` for each recording, then `PATCH /admin/api/listening/tests/{id}/status` with `{"status":"published"}`. A test cannot be published before its recordings.
3. **Check:** `curl https://api.<domain>/v1/listening/tests` lists the published tests.

Day to day, use the **Listening** screen of the dashboard instead: it lists tests and recordings, changes their status, edits text, questions and keys, adds a recording (audio upload plus typed transcript) and builds tests. Search and filter both lists by type, level, exam or status. Delete is refused while an item is published (retire it first) or while a test uses a recording (the *Used by* column names them); *Delete the N retired that match* removes every retired item the filters show. **Unused files**, at the bottom, finds files under `listening/` that no recording uses (such as files of content removed in a migration) and deletes them.
4. **Take something down:** retire the test first, then its recordings. Retiring is reversible; nothing is deleted.

Importing an id again updates it. A changed recording is stored under a new file name (files are cached for a year) and the old file is removed. Every step is in the audit log.

`./gradlew :server:loadListening` does the same from a development machine, and needs the `R2_*` and `DATABASE_*` settings.

## Speaking prompts

Speaking content is text only (the JSON files in `content/speaking/`, see its README: about 2,000 prompts in nine task types). Load it from the dashboard (**Speaking → Import**, several files at once) or with the import token:

```sh
curl -sS -X POST "https://api.<domain>/admin/api/speaking/import" \
  -H "Authorization: Bearer $IMPORT_TOKEN" -H "Content-Type: application/json" \
  --data-binary @content/speaking/interview-01.json   # one call per file
```

It is all-or-nothing and idempotent; new prompts are **drafts**. Read each one on the Speaking screen of the dashboard and publish it: learners see only published prompts. Retire instead of deleting once learners have answered. Recordings are never stored; a learner can delete their answers (transcript and scores) from "My answers", and deleting the account removes them too.

Speaking answers need Whisper (`WHISPER_MODEL`, same as Listen & repeat) and run up to two minutes of audio through it: if answers are slow, check the **System** page and give the instance more CPU.

## Exercise sets (grammar, vocabulary, reading)

Exercise content is text only (the JSON files in `content/exercises/`, see its README: more than 1,000 questions in sets of about ten). Load it from the dashboard (**Features → Grammar, Vocabulary, Reading or Writing → Import JSON files**, several at once) or with the import token:

```sh
curl -sS -X POST "https://api.<domain>/admin/api/exercises/import" \
  -H "Authorization: Bearer $IMPORT_TOKEN" -H "Content-Type: application/json" \
  --data-binary @content/exercises/grammar-01.json   # one call per file
```

All-or-nothing and idempotent; new sets are **drafts**. Read the sets on the dashboard (Open shows every question, key and explanation) and publish them: learners see only published sets. Retire instead of deleting once learners have answered. Deleting an account deletes its attempts.

## Operations

| Task | How |
| --- | --- |
| Deploy | Merge to `main`, or Actions → Backend → Run workflow. Config changes (variables, secrets) apply on the next deploy |
| Logs | `ssh ubuntu@<host> 'cd examelon && docker compose logs -f api'` |
| Roll back | Re-run the deploy of an earlier commit, or on the VM `API_IMAGE=ghcr.io/<owner>/examelon-api:<sha> docker compose up -d` |
| Reload Caddy by hand | `cd ~/proxy && docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile` (deploys already do this). Caddy is shared by every app on the VM; Examelon's site is `~/proxy/sites/examelon.caddy` |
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
| Port 80/443 times out | Cloud security list or the VM's iptables is closed ([step 3](environment-setup.md#3-oracle-cloud-vm)). *Refused* means the network is fine and nothing listens yet: start the shared proxy (`cd ~/proxy && docker compose up -d`) |
| Deploy fails with "The shared proxy is not running" | The VM has no `~/proxy` stack yet, or its network is gone. Set it up ([step 3](environment-setup.md#3-oracle-cloud-vm), the shared proxy) and run the deploy again |
| A Caddyfile change (headers, upload limit) has no effect | Caddy keeps the old config until reloaded. Deploys do it; by hand: `cd ~/proxy && docker compose exec -T caddy caddy reload --config /etc/caddy/Caddyfile` |
| Server fails to start, "DATABASE_URL is set but R2_PUBLIC_BASE_URL is not" | Set both or neither |
| Flyway or connection errors on start | `DATABASE_URL` is the direct host (IPv6 only) or the transaction pooler (6543). Use the session pooler, port 5432, user `postgres.<ref>` |
| Deploy fails at "Write server settings" | The message names the variable: missing `SUPABASE_URL`, a partial group, an invalid `R2_BUCKET`, or a value with a quote or newline. It fails before touching the server |
| Deploy fails at "Build and push image" | `repository name must be lowercase` means the image name was uppercased (handled); `unauthorized` means Workflow permissions are not Read and write |
| `/v1/listen-repeat/clips` shows `"audioUrl":null` | The server is on the bundled clips: `DATABASE_URL` and `R2_PUBLIC_BASE_URL` are not set |
| Scoring answers 503 | Whisper is not configured (local runs: set `WHISPER_MODEL`). In the image it is built in, so check the System page |
| Scoring is slow | Whisper runs on the VM's CPU. Give the instance more OCPUs |

## Log retention (privacy policy: 30 days at most)

Container logs hold IP addresses, so the privacy policy promises they are kept 30 days at most. `deploy/docker-compose.yml` and the shared proxy's `deploy/proxy/docker-compose.yml` rotate them by size (10 MB, 3 files), which alone does not bound the time on a quiet server. **Once, on the VM**, add a monthly job that recreates the containers (Docker deletes a removed container's logs):

```
crontab -e
0 4 1 * *  cd ~/examelon && docker compose up -d --force-recreate >/dev/null 2>&1; cd ~/proxy && docker compose up -d --force-recreate >/dev/null 2>&1
```

Every deploy also recreates the containers, which clears the logs too. Check with `docker inspect --format '{{.State.StartedAt}}' examelon-api-1` that the container is younger than 30 days.
