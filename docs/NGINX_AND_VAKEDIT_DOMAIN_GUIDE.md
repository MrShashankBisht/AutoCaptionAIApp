# Modular Nginx Architecture & `vakedit.com` Multi-Environment Setup Guide

This document explains the refactored Nginx layout using `sites-available` and `sites-enabled`, the migration of **VakEdit** (formerly **WESHOT**) and **Whisper AI** from `shashankbisht.com` to `vakedit.com` across `dev`, `staging`, and `production`, DNS configuration, SSL certificate issuance, and the remaining app/OAuth checklist.

---

## 1. Architecture Overview

Instead of maintaining a single monolithic `/etc/nginx/nginx.conf`, Nginx configuration is split into focused, reusable modules under `infrastructure/nginx/`:

```text
infrastructure/nginx/
├── nginx.conf                         # Global worker/http settings, WebSocket map, includes
├── conf.d/
│   └── upstreams.conf                 # All upstream backend port pools (127.0.0.1:*)
├── snippets/
│   ├── acme-challenge.conf            # Shared Let's Encrypt HTTP-01 location
│   ├── proxy-headers.conf             # Shared HTTP/1.1, WebSocket & X-Forwarded-* headers
│   └── ssl-params.conf                # Shared TLSv1.2/TLSv1.3 & cipher hardening
├── sites-available/
│   ├── shashankbisht.com.conf         # Portfolio, pgAdmin, Ollama
│   └── vakedit.com.conf               # VakEdit + Whisper AI (prod, staging, dev)
└── sites-enabled/
    ├── shashankbisht.com.conf -> ../sites-available/shashankbisht.com.conf
    └── vakedit.com.conf       -> ../sites-available/vakedit.com.conf
```

### Traffic Flow

```mermaid
flowchart LR
    Internet["Internet (HTTPS :443 / HTTP :80)"] --> Nginx["Nginx Reverse Proxy (SNI + Host routing)"]

    Nginx -->|"shashankbisht.com / www.shashankbisht.com"| SB["sites-available/shashankbisht.com.conf"]
    SB -->|"/"| Portfolio["portfolio (127.0.0.1:3001-3003)"]
    SB -->|"/admin/db/"| PgAdmin["pgadmin (127.0.0.1:8080)"]
    SB -->|"/ollama/"| Ollama["ollama_raw (127.0.0.1:11434)"]

    Nginx -->|"vakedit.com / www.vakedit.com"| VE["sites-available/vakedit.com.conf"]
    Nginx -->|"staging.vakedit.com"| VE
    Nginx -->|"dev.vakedit.com"| VE

    VE -->|"www.vakedit.com /"| VakEditProd["vakedit_prod_api (127.0.0.1:8303)"]
    VE -->|"www.vakedit.com /whisper/*"| WhisperProd["whisper_prod (8103 / 8203)"]

    VE -->|"staging.vakedit.com /"| VakEditStg["vakedit_staging_api (127.0.0.1:8302)"]
    VE -->|"staging.vakedit.com /whisper/*"| WhisperStg["whisper_staging (8102 / 8202)"]

    VE -->|"dev.vakedit.com /"| VakEditDev["vakedit_dev_api (127.0.0.1:8301)"]
    VE -->|"dev.vakedit.com /whisper/*"| WhisperDev["whisper_dev (8101 / 8201)"]
```

### Why `sites-available` + `sites-enabled`?
- **Separation by domain:** Each domain lives in its own file under `sites-available/`.
- **Safe toggling:** Enable a site with a symlink in `sites-enabled/` or disable it by removing the symlink without deleting the config file.
- **No boilerplate repetition:** Shared TLS settings (`snippets/ssl-params.conf`), ACME challenges (`snippets/acme-challenge.conf`), and proxy/WebSocket headers (`snippets/proxy-headers.conf`) are defined once.
- **Nginx header-inheritance safety:** `snippets/proxy-headers.conf` is `include`d inside every `location` block so adding location-specific headers (such as `X-Forwarded-Prefix` or `X-Script-Name`) never silently drops the base `proxy_set_header` rules.

---

## 2. DNS Configuration (`vakedit.com`)

Based on the GoDaddy DNS panel for `vakedit.com`, the domain points to public IP `103.158.239.152`:

| Type | Name | Value / Target | Purpose |
| :--- | :--- | :--- | :--- |
| `A` | `@` | `103.158.239.152` | Root domain (`vakedit.com`) |
| `CNAME` | `www` | `vakedit.com.` | Production domain (`www.vakedit.com`) |
| `CNAME` | `staging` | `vakedit.com.` | Staging environment (`staging.vakedit.com`) |
| `CNAME` | `dev` | `vakedit.com.` | Development environment (`dev.vakedit.com`) |
| `CNAME` | `email`, `secureserver1._domainkey`, `secureserver2._domainkey` | GoDaddy mail servers | Email & DKIM (keep unchanged) |

> [!NOTE]
> The DNS panel also shows `CNAME _acme-challenge -> vakedit.com.a2a5947319618a50.dcv.cloudflare.com.`.
> Certbot's **HTTP-01** validation (`--webroot -w /var/www/html`) verifies ownership over HTTP port `80` at `/.well-known/acme-challenge/` and does **not** query `_acme-challenge` DNS TXT records, so it works without conflicting with that CNAME. (Only DNS-01 Certbot plugins would conflict with a `_acme-challenge` CNAME.)

---

## 3. Complete Domain & Port Routing Matrix

### A. `shashankbisht.com` (`sites-available/shashankbisht.com.conf`)

| Hostname | Public Path | Upstream Pool | Local Loopback Target | Notes |
| :--- | :--- | :--- | :--- | :--- |
| `shashankbisht.com`, `www.shashankbisht.com` | `/` | `portfolio` | `127.0.0.1:3001`, `3002`, `3003` | `least_conn` Node.js cluster |
| `shashankbisht.com`, `www.shashankbisht.com` | `/admin/db/` | `pgadmin` | `127.0.0.1:8080` | Sets `X-Script-Name /admin/db` |
| `shashankbisht.com`, `www.shashankbisht.com` | `/ollama/` | `ollama_raw` | `127.0.0.1:11434` | `proxy_buffering off`, 300s timeouts |

*(WESHOT and Whisper Studio routes were moved out of `shashankbisht.com.conf` and into `vakedit.com.conf`.)*

### B. `vakedit.com` (`sites-available/vakedit.com.conf`)

| Environment | Hostname | Public URL / Path | Upstream Pool | Local Loopback | Details |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Production** | `www.vakedit.com`, `vakedit.com` | `/` | `vakedit_prod_api` | `127.0.0.1:8303` | VakEdit API root; `/docs` → `/swagger-ui.html`, `128M` upload limit |
| **Production** | `www.vakedit.com`, `vakedit.com` | `/whisper/` | `whisper_prod_frontend` | `127.0.0.1:8103` | Whisper Studio Prod UI (`/whisper` → `/whisper/`) |
| **Production** | `www.vakedit.com`, `vakedit.com` | `/whisper/api/` | `whisper_prod_api` | `127.0.0.1:8203` | Whisper Studio Prod API (`/whisper/docs` → `/whisper/api/v1/docs`, `2048M` limit, unbuffered) |
| **Staging** | `staging.vakedit.com` | `/` | `vakedit_staging_api` | `127.0.0.1:8302` | VakEdit Staging API root; `/docs` → `/swagger-ui.html` |
| **Staging** | `staging.vakedit.com` | `/whisper/` | `whisper_staging_frontend` | `127.0.0.1:8102` | Whisper Studio Staging UI |
| **Staging** | `staging.vakedit.com` | `/whisper/api/` | `whisper_staging_api` | `127.0.0.1:8202` | Whisper Studio Staging API |
| **Development** | `dev.vakedit.com` | `/` | `vakedit_dev_api` | `127.0.0.1:8301` | VakEdit Dev API root; `/docs` → `/swagger-ui.html` |
| **Development** | `dev.vakedit.com` | `/whisper/` | `whisper_dev_frontend` | `127.0.0.1:8101` | Whisper Studio Dev UI |
| **Development** | `dev.vakedit.com` | `/whisper/api/` | `whisper_dev_api` | `127.0.0.1:8201` | Whisper Studio Dev API |

> [!IMPORTANT]
> Because VakEdit is now mounted at `/` on each environment subdomain instead of `/weshot/`, `/weshot-staging/`, or `/weshot-dev/`, `X-Forwarded-Prefix` is omitted on VakEdit `/` locations. Spring Boot (`server.forward-headers-strategy: framework`) combined with `X-Forwarded-Proto https`, `X-Forwarded-Host $host`, and `X-Forwarded-Port 443` automatically resolves Swagger/OpenAPI URLs to `https://www.vakedit.com`, `https://staging.vakedit.com`, and `https://dev.vakedit.com`.

---

## 4. File-by-File Reference

- **[`infrastructure/nginx/nginx.conf`](../infrastructure/nginx/nginx.conf)** — Minimal main config (`worker_processes`, `events`, `http`, `$connection_upgrade` map, `include /etc/nginx/conf.d/*.conf;`, `include /etc/nginx/sites-enabled/*;`).
- **[`infrastructure/nginx/conf.d/upstreams.conf`](../infrastructure/nginx/conf.d/upstreams.conf)** — All upstream server pools for Portfolio, pgAdmin, Ollama, Whisper (`dev`/`staging`/`prod`), and VakEdit/WESHOT (`dev`/`staging`/`prod`).
- **[`infrastructure/nginx/snippets/ssl-params.conf`](../infrastructure/nginx/snippets/ssl-params.conf)** — TLS 1.2/1.3 cipher suite settings.
- **[`infrastructure/nginx/snippets/acme-challenge.conf`](../infrastructure/nginx/snippets/acme-challenge.conf)** — Serves `/.well-known/acme-challenge/` from `/var/www/html`.
- **[`infrastructure/nginx/snippets/proxy-headers.conf`](../infrastructure/nginx/snippets/proxy-headers.conf)** — Standard `proxy_http_version 1.1`, WebSocket `Upgrade`/`Connection`, `Host`, `X-Real-IP`, `X-Forwarded-For`, and `X-Forwarded-Proto https`.
- **[`infrastructure/nginx/sites-available/shashankbisht.com.conf`](../infrastructure/nginx/sites-available/shashankbisht.com.conf)** — HTTP→HTTPS redirect and HTTPS routing for `shashankbisht.com`.
- **[`infrastructure/nginx/sites-available/vakedit.com.conf`](../infrastructure/nginx/sites-available/vakedit.com.conf)** — HTTP→HTTPS redirect for all 4 `vakedit.com` hostnames + separate HTTPS server blocks for Production (`vakedit.com`, `www.vakedit.com`), Staging (`staging.vakedit.com`), and Development (`dev.vakedit.com`).
- **[`scripts/apply-nginx.sh`](../scripts/apply-nginx.sh)** — Backs up `/etc/nginx/{nginx.conf,conf.d,snippets,sites-available,sites-enabled}` to `/etc/nginx/backups/<timestamp>/`, installs the modular files, refreshes `sites-enabled` symlinks, validates with `nginx -t` (auto-restoring on failure), and reloads Nginx.
- **[`.github/workflows/server-ci.yml`](../.github/workflows/server-ci.yml)** — Validates the modular directory structure inside `nginx:1.27-alpine` with temporary certs for both `shashankbisht.com` and `vakedit.com`.

---

## 5. VPS Rollout & SSL Certificate Setup

> [!WARNING]
> **Order matters on first-time setup!**
> `vakedit.com.conf` references `/etc/letsencrypt/live/vakedit.com/fullchain.pem` and `privkey.pem`. If you enable `vakedit.com.conf` *before* generating that certificate, `nginx -t` will fail because the `.pem` files do not exist yet.

### Step 1: Verify DNS Resolution
Confirm all four hostnames resolve to `103.158.239.152`:
```bash
dig +short vakedit.com www.vakedit.com staging.vakedit.com dev.vakedit.com
```

### Step 2: Bootstrap HTTP-01 Verification & Issue the Multi-Domain SSL Certificate
Ensure `/var/www/html` exists and temporarily add an HTTP-only block on port `80` (if `vakedit.com` is not yet served by Nginx) so Certbot can complete HTTP-01 verification:

```bash
sudo mkdir -p /var/www/html

sudo tee /etc/nginx/sites-available/vakedit-bootstrap.conf >/dev/null <<'EOF'
server {
    listen 80;
    server_name vakedit.com www.vakedit.com staging.vakedit.com dev.vakedit.com;

    location ^~ /.well-known/acme-challenge/ {
        root /var/www/html;
        default_type text/plain;
    }

    location / {
        return 200 "vakedit bootstrap\n";
    }
}
EOF

sudo ln -sfn ../sites-available/vakedit-bootstrap.conf /etc/nginx/sites-enabled/vakedit-bootstrap.conf
sudo nginx -t && sudo systemctl reload nginx
```

Request a single SAN certificate covering all four hostnames (`vakedit.com`, `www.vakedit.com`, `staging.vakedit.com`, `dev.vakedit.com`):
```bash
sudo certbot certonly --webroot -w /var/www/html \
  -d vakedit.com \
  -d www.vakedit.com \
  -d staging.vakedit.com \
  -d dev.vakedit.com
```

Remove the temporary bootstrap file once `/etc/letsencrypt/live/vakedit.com/` is created:
```bash
sudo rm -f /etc/nginx/sites-enabled/vakedit-bootstrap.conf /etc/nginx/sites-available/vakedit-bootstrap.conf
```

### Step 3: Apply the Modular Nginx Configuration
```bash
sudo bash ~/deployments/vakedit-server/prod/scripts/apply-nginx.sh
```

### Step 4: Verify Live Endpoints & Certificate Auto-Renewal
```bash
# Test Let's Encrypt auto-renewal
sudo certbot renew --dry-run

# Verify VakEdit API across all 3 environments
curl -fsS https://www.vakedit.com/actuator/health/readiness
curl -fsS https://staging.vakedit.com/actuator/health/readiness
curl -fsS https://dev.vakedit.com/actuator/health/readiness

# Verify Whisper AI across all 3 environments
curl -I https://www.vakedit.com/whisper/
curl -I https://staging.vakedit.com/whisper/
curl -I https://dev.vakedit.com/whisper/
```

---

## 6. Managing Future Domains (`sites-available` / `sites-enabled`)

- **Add a new domain:**
  1. Add any new upstreams to `infrastructure/nginx/conf.d/upstreams.conf`.
  2. Create `infrastructure/nginx/sites-available/<domain>.conf` using `snippets/acme-challenge.conf`, `snippets/ssl-params.conf`, and `snippets/proxy-headers.conf`.
  3. Create the symlink:
     ```bash
     ln -sfn ../sites-available/<domain>.conf infrastructure/nginx/sites-enabled/<domain>.conf
     ```
  4. Apply with `sudo bash scripts/apply-nginx.sh`.
- **Temporarily disable a domain:**
  ```bash
  sudo rm /etc/nginx/sites-enabled/<domain>.conf
  sudo nginx -t && sudo systemctl reload nginx
  ```

---

## 7. Application & Codebase Cutover Checklist

Moving the domain from `shashankbisht.com/weshot*` to `vakedit.com` subdomains affects several application-level settings that still reference `shashankbisht.com` or `/weshot*`:

1. **Whisper Studio Dev & Staging Frontend Base Path (`8101`, `8102`):**
   - Previously, dev and staging frontends were served under `/whisper-dev/` and `/whisper-staging/` on `shashankbisht.com`.
   - Under the new domain layout, they are served at `https://dev.vakedit.com/whisper/` and `https://staging.vakedit.com/whisper/`.
   - Ensure the Whisper Studio frontend builds for `dev` (`8101`) and `staging` (`8102`) use `/whisper/` as their router/asset base path (matching `prod` on `8103`).
2. **Backend OAuth Redirect Allowlist:**
   - [`server/src/main/kotlin/com/vakedit/server/service/GoogleOAuthFlowService.kt`](../server/src/main/kotlin/com/vakedit/server/service/GoogleOAuthFlowService.kt#L162) currently allows `shashankbisht.com` and `www.shashankbisht.com` in `validateClientRedirectUri`. Add `vakedit.com`, `www.vakedit.com`, `staging.vakedit.com`, and `dev.vakedit.com`.
3. **CORS Origins:**
   - Update `CORS_ORIGINS` in each server `.env` (`~/deployments/vakedit-server/{dev,staging,prod}/.env`), [`server/src/main/resources/application.yml`](../server/src/main/resources/application.yml#L77), and [`.env.server.example`](../.env.server.example#L44) to include `https://vakedit.com`, `https://www.vakedit.com`, `https://staging.vakedit.com`, and `https://dev.vakedit.com`.
4. **External OAuth Provider Consoles (Google & LinkedIn):**
   - Update authorized JavaScript origins and OAuth callback URIs in Google Cloud Console and LinkedIn Developer Portal to:
     - `https://www.vakedit.com/login/oauth2/code/{google|linkedin}` (and `api/v1/auth/...` callbacks)
     - `https://staging.vakedit.com/...`
     - `https://dev.vakedit.com/...`
5. **Android / KMP Client Base URLs:**
   - Update `API_BASE_URL` in [`composeApp/build.gradle.kts`](../composeApp/build.gradle.kts#L135-L149) (and defaults in [`CloudModels.kt`](../core/domain/src/commonMain/kotlin/com/vakedit/core/domain/model/CloudModels.kt#L6) / [`ProjectsViewModel.kt`](../feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/ProjectsViewModel.kt#L43)):
     - `development` → `https://dev.vakedit.com`
     - `staging` → `https://staging.vakedit.com`
     - `production` → `https://www.vakedit.com`
6. **Smoke Test & Deploy Scripts:**
   - Update [`scripts/smoke-test-server.sh`](../scripts/smoke-test-server.sh) (remove `/weshot*` prefix and test against `dev.vakedit.com`, `staging.vakedit.com`, `www.vakedit.com`) and [`scripts/deploy-server.sh`](../scripts/deploy-server.sh) (`PUBLIC_PREFIX` log output).
