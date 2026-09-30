# Production deployment (single VM, Docker Compose)

Runs `mysql`, `backend`, `frontend` and a `caddy` TLS-terminating reverse proxy on one
Docker host. Caddy gets a Let's Encrypt certificate automatically for `FINANCE_DOMAIN`,
so both the frontend and `/api/*` are served from one origin — required for the
session-cookie + CSRF auth model both apps use.

Provisioning a server from scratch on AWS (launching the EC2 instance, installing
Docker, opening the right ports, wiring up the GitHub Actions SSH key)? See
[EC2_SETUP.md](EC2_SETUP.md) — the rest of this document assumes that's already done.

## Prerequisites on the server

- Docker Engine + the Compose plugin (`docker compose version` works).
- DNS `A`/`AAAA` record for `FINANCE_DOMAIN` pointing at this server's public IP.
- Ports 80 and 443 open inbound (80 is needed for the ACME HTTP challenge).
- Both repos cloned as siblings:

  ```bash
  mkdir -p ~/finance-flow && cd ~/finance-flow
  git clone https://github.com/ankitpal26/finance_flow finance-flow-backend
  git clone https://github.com/ankitpal26/finance-flow-frontend.git finance-flow-frontend
  ```

## First-time setup

```bash
cd ~/finance-flow/finance-flow-backend/deploy/production
cp .env.prod.example .env
# edit .env: FINANCE_DOMAIN, DB passwords, SMTP, and (once ready) Twilio/WhatsApp keys
chmod 600 .env

./deploy.sh
```

`FINANCE_PHONE_ENCRYPTION_KEY` / `FINANCE_PHONE_LOOKUP_HMAC_KEY` (only needed once
`WHATSAPP_ENABLED=true`) must each be a base64-encoded 32-byte key:

```bash
openssl rand -base64 32
```

## Deploying a code change (either repo, or both)

```bash
cd ~/finance-flow/finance-flow-backend/deploy/production
./deploy.sh
```

This pulls both repos, rebuilds only the images whose source changed, and brings the
stack up. `frontend` waits on `backend`'s `/actuator/health` via `depends_on:
condition: service_healthy`, so a new frontend never comes up in front of a backend
that isn't ready — the ordering that matters is handled for you.

Flyway runs schema migrations automatically on backend startup
(`ddl-auto=validate`), so a migration shipped in the same deploy as app code must
stay compatible with rows already in the table until the deploy completes.

## Push-to-deploy (GitHub Actions)

Both repos have `.github/workflows/deploy.yml`: on every push to `main`/`master` it
runs that repo's own tests/build, then — only if those pass — SSHes into the server
and runs `deploy.sh`. Since `deploy.sh` itself `git pull`s **both** repos, either
repo's push deploys the current state of both; a `flock` in `deploy.sh` (see the top
of the script) serializes the two workflows if they land at nearly the same time so
they don't run `docker compose build`/`up` concurrently.

### One-time setup

1. Create a dedicated deploy key and restrict it on the server:

   ```bash
   ssh-keygen -t ed25519 -f ~/.ssh/finance_flow_deploy -N ""
   # on the server, as the deploy user:
   mkdir -p ~/.ssh && cat finance_flow_deploy.pub >> ~/.ssh/authorized_keys
   chmod 700 ~/.ssh && chmod 600 ~/.ssh/authorized_keys
   ```

2. In **each** repo (Settings → Secrets and variables → Actions — or once at the org
   level if both repos are in the same GitHub organization), add:

   | Secret | Value |
   |---|---|
   | `DEPLOY_HOST` | server hostname or IP |
   | `DEPLOY_USER` | the SSH deploy user |
   | `DEPLOY_SSH_KEY` | contents of `finance_flow_deploy` (the **private** key) |
   | `DEPLOY_SSH_PORT` | optional, defaults to `22` |
   | `DEPLOY_SCRIPT_PATH` | `~/finance-flow/finance-flow-backend/deploy/production/deploy.sh` |

3. Create a `production` GitHub Environment in each repo (Settings → Environments) if
   you want required reviewers/approval before the `deploy` job runs — the workflow
   already targets `environment: production`, so adding protection rules there is
   enough; no workflow change needed.

### What happens on push

- Backend push → `mvnw clean verify` (Testcontainers integration tests) → deploy.
- Frontend push → `npm ci && npm run test && npm run build` → deploy.
- Either failing stops before touching the server.

## Rollback

```bash
git -C ../.. log --oneline -5        # find the previous good backend commit
git -C ../.. checkout <commit>
git -C ../../../finance-flow-frontend log --oneline -5
git -C ../../../finance-flow-frontend checkout <commit>
./deploy.sh
```

A migration cannot be un-run this way — rolling back past a migration requires a new
forward (compensating) migration, not a checkout.

## Logs / status

```bash
docker compose -f docker-compose.prod.yml ps
docker compose -f docker-compose.prod.yml logs -f backend
docker compose -f docker-compose.prod.yml logs -f frontend
```

## What's intentionally not in this stack

- Mailpit — dev-only; production uses the real SMTP values in `.env`.
- A `frontend`/`backend` port publish — only Caddy binds 80/443; the other services
  are reachable only on the internal Compose network.
