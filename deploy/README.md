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
3. The settings file, typed on the server (see `.env.example`):

```sh
mkdir -p ~/examelon && nano ~/examelon/.env && chmod 600 ~/examelon/.env
```

4. A deploy-only SSH key. On your machine: `ssh-keygen -t ed25519 -f deploy_key -N "" -C github-deploy`, append `deploy_key.pub` to `~/.ssh/authorized_keys` on the VM, then delete both local files after step 5.

**On GitHub** (Settings → Environments → `production` → Secrets)

| Secret | Value |
| --- | --- |
| `DEPLOY_HOST` | `api.examelon.app` or the reserved IP |
| `DEPLOY_USER` | `ubuntu` |
| `DEPLOY_SSH_KEY` | the private key (`deploy_key`) |
| `DEPLOY_KNOWN_HOSTS` | output of `ssh-keyscan -t ed25519 <host>` |

Then, to allow the workflow to push the image: Settings → Actions → General → Workflow permissions → *Read and write permissions*.

## Operating

- Logs: `ssh ubuntu@api.examelon.app 'cd examelon && docker compose logs -f api'`.
- Roll back: re-run the deploy job of an earlier commit, or on the VM `API_IMAGE=ghcr.io/<owner>/examelon-api:<sha> docker compose up -d`.
- Containers restart on their own after a reboot.
- Whisper runs on the VM's CPU. Resize the instance if transcription feels slow.
