# Provisioning an AWS EC2 server for this stack

One-time setup to get from "no server" to "push-to-deploy working." Do these steps
in order; each later step depends on the one before it.

## 1. Launch the EC2 instance

AWS Console → EC2 → **Launch instance**.

| Setting | Value | Why |
|---|---|---|
| AMI | Ubuntu Server 24.04 LTS | Matches the `apt`-based Docker install below. |
| Instance type | `t3.small` minimum (2 GiB RAM); `t3.medium` (4 GiB) if you can | Maven (`mvn verify`-style image build) and the npm/Vite build both run inside `docker build` on this box — 1 GiB (`t3.micro`) will OOM. If you must use `t3.micro`, add the swap file in step 7. |
| Storage | 30 GiB gp3 | Docker images, layer cache, MySQL data and build cache add up. |
| Key pair | Create new, download the `.pem` | Only used for your own SSH access, not GitHub's. |
| Network settings → Security group | See table below | |

Security group inbound rules:

| Port | Source | Purpose |
|---|---|---|
| 22 (SSH) | Your IP (`/32`), or `0.0.0.0/0` if your IP changes often | Your own access **and** GitHub Actions' deploy SSH (Actions runner IPs are not fixed/publishable, so this can't be narrowed to GitHub specifically — key-only auth, which Ubuntu's AMI already defaults to, is what actually protects this port). |
| 80 (HTTP) | `0.0.0.0/0` | Required for Caddy's Let's Encrypt HTTP-01 challenge, and for redirecting to HTTPS. |
| 443 (HTTPS) | `0.0.0.0/0` | The app. |

Leave 3306 (MySQL) and 8080 (backend) **closed** — they're only reached over the
internal Docker network, never from the internet (see `docker-compose.prod.yml`,
which doesn't publish ports for `mysql` or `backend`).

After launch: **Allocate an Elastic IP** and associate it with the instance, so the
public IP survives a stop/restart — your DNS record depends on it not changing.

## 2. Point DNS at it

Create an `A` record: `FINANCE_DOMAIN` → the Elastic IP. Give it a few minutes to
propagate before step 6 (Caddy's certificate request needs it resolvable).

## 3. Connect

```bash
chmod 400 your-key.pem
ssh -i your-key.pem ubuntu@<elastic-ip>
```

## 4. Install Docker Engine + Compose plugin

Official Docker apt repo (not the older `docker.io` Ubuntu package, which lags
behind and doesn't include the Compose plugin):

```bash
sudo apt-get update
sudo apt-get install -y ca-certificates curl git

sudo install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | sudo gpg --dearmor -o /etc/apt/keyrings/docker.gpg
sudo chmod a+r /etc/apt/keyrings/docker.gpg

echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu \
  $(. /etc/os-release && echo $VERSION_CODENAME) stable" | \
  sudo tee /etc/apt/sources.list.d/docker.list > /dev/null

sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
```

Let your user run `docker` without `sudo` (needed since `deploy.sh` calls `docker
compose` directly):

```bash
sudo usermod -aG docker ubuntu
```

Log out and back in (group membership only applies to new sessions), then confirm:

```bash
docker run hello-world
docker compose version
```

## 5. Clone both repos as siblings

`deploy.sh` assumes this exact layout — it resolves the frontend repo as
`../finance-flow-frontend` relative to the backend repo root:

```bash
mkdir -p ~/finance-flow && cd ~/finance-flow
git clone https://github.com/ankitpal26/finance_flow finance-flow-backend
git clone https://github.com/ankitpal26/finance-flow-frontend.git finance-flow-frontend
```

## 6. Configure secrets and go live once, manually

```bash
cd ~/finance-flow/finance-flow-backend/deploy/production
cp .env.prod.example .env
nano .env   # FINANCE_DOMAIN, DB passwords, SMTP creds — see the file's comments
chmod 600 .env

# only if/when you turn on WHATSAPP_ENABLED=true:
openssl rand -base64 32   # run twice, for FINANCE_PHONE_ENCRYPTION_KEY and _HMAC_KEY

chmod +x deploy.sh
./deploy.sh
```

Watch it come up:

```bash
docker compose -f docker-compose.prod.yml ps      # all should show "healthy"
curl -I https://your-domain.example/healthz
```

If Caddy fails to get a certificate, it's almost always DNS not resolving yet or
port 80 not actually reachable — check `docker compose -f docker-compose.prod.yml
logs caddy`.

## 7. Give GitHub Actions its own SSH key

Don't reuse your personal `.pem`. Generate a dedicated key **on the server**, so the
private key never has to be copied around on your own machine:

```bash
ssh-keygen -t ed25519 -f ~/.ssh/finance_flow_deploy -N ""
cat ~/.ssh/finance_flow_deploy.pub >> ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys

cat ~/.ssh/finance_flow_deploy   # copy this whole private key block, next step needs it
```

## 8. Add GitHub secrets — in *each* repo

Repo → Settings → Secrets and variables → Actions → New repository secret (do this
in both `finance-flow-backend` and `finance-flow-frontend`, or once at the
organization level if both repos belong to the same GitHub org):

| Secret | Value |
|---|---|
| `DEPLOY_HOST` | the Elastic IP or `FINANCE_DOMAIN` |
| `DEPLOY_USER` | `ubuntu` |
| `DEPLOY_SSH_KEY` | the private key from step 7 (paste the whole thing, including the `BEGIN`/`END` lines) |
| `DEPLOY_SSH_PORT` | optional, `22` is the default |
| `DEPLOY_SCRIPT_PATH` | `/home/ubuntu/finance-flow/finance-flow-backend/deploy/production/deploy.sh` |

Use the absolute path for `DEPLOY_SCRIPT_PATH` (not `~/...`) — it's the value handed
straight to the remote shell over SSH and an absolute path removes any doubt about
expansion.

## 9. Push

```bash
git push origin main   # or master — whichever this repo actually uses
```

Open the repo's **Actions** tab and watch `test` run, then `deploy`. Once it's green,
`ssh ubuntu@<host> 'cd ~/finance-flow/finance-flow-backend/deploy/production &&
docker compose -f docker-compose.prod.yml ps'` will show freshly recreated
containers.

## Operational notes specific to EC2

- **Elastic IP**: without one, stopping/starting the instance gets you a new public
  IP and your DNS (and thus Caddy's certificate) breaks silently.
- **Swap** (only if you're on `t3.micro`/`t3.small` and see the Maven build get
  OOM-killed):

  ```bash
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile
  sudo mkswap /swapfile && sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
  ```
- **Reboot survival**: `docker-ce` enables the `docker` systemd service by default,
  and every service in `docker-compose.prod.yml` has `restart: unless-stopped`, so
  an instance reboot brings the whole stack back on its own.
- **Backups**: MySQL data lives in the `finance-flow-mysql` named volume on the
  instance's EBS root volume. Either enable AWS Backup on that volume, or cron a
  `mysqldump` off-box — a lost EBS volume with no separate backup is a full data
  loss, Elastic IP or not.
