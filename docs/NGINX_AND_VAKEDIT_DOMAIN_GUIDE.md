# VakEdit Hybrid Domain, Route 53 DNS, CloudFront & VPS Nginx Guide

This document describes the live DNS, TLS, AWS CloudFront, and VPS Nginx routing across `vakedit.com` (`prod` on AWS; `dev`/`staging`/Whisper on VPS `103.158.239.152`) and `shashankbisht.com` (VPS).

---

## 1. Authoritative DNS Architecture (Route 53 `Z085933038FCT2XW43447`)

Domain registration remains on GoDaddy while authoritative DNS nameservers point to **AWS Route 53** (managed by OpenTofu in `vakedit-server/infrastructure/terraform/stacks/dns`):

| Record | Type | Value / Target | Purpose |
| :--- | :--- | :--- | :--- |
| `vakedit.com`, `www.vakedit.com` | `A` / `AAAA` Alias | CloudFront (`dh9rcr8pb1uhe.cloudfront.net`) | Production web + API + `/whisper/*` |
| `alb-prod.vakedit.com` | `A` Alias | AWS `prod` ALB (`ap-south-1`) | CloudFront → ALB HTTPS origin |
| `dev.vakedit.com` | `A` | `103.158.239.152` | Development web + API + Whisper on VPS |
| `staging.vakedit.com` | `A` | `103.158.239.152` | Staging web + API + Whisper on VPS |
| `whisper.vakedit.com`, `whisper-prod`, `whisper-staging`, `whisper-dev` | `A` | `103.158.239.152` | Direct VPS Whisper Studio origin hostnames |
| `@` `MX`, `@` `TXT` (SPF), `_dmarc` `TXT`, `email` `CNAME`, `_autodiscover._tcp` `SRV` | Mail | `secureserver.net` | Preserved GoDaddy email & domain verification |

---

## 2. Production Traffic Flow (`https://vakedit.com` & `www.vakedit.com` → AWS)

```text
Internet / Mobile / Desktop / Browser
   │ (Route 53 ALIAS + us-east-1 ACM TLS)
   ▼
Amazon CloudFront (E2Z730P9BM1OI2 / dh9rcr8pb1uhe.cloudfront.net)
   ├── /* ──────────────────────────────────────▶ S3 Bucket (vakedit-server-prod-web-072337754012, OAC)
   ├── /api/*, /actuator/*, /oauth2/*,
   │   /login/oauth2/*, /swagger-ui*,
   │   /v3/api-docs*, /privacy* ────────────────▶ ALB (alb-prod.vakedit.com, 360s timeout)
   │                                                  └─▶ ECS Fargate (:8080) ─▶ RDS PostgreSQL 16
   └── /whisper, /whisper/* ────────────────────▶ https://whisper.vakedit.com (VPS 103.158.239.152)
                                                      └─▶ whisper_prod_frontend (:8103) / whisper_prod_api (:8203)
```

- **TLS Certificates**:
  - CloudFront edge: AWS ACM wildcard cert (`vakedit.com`, `*.vakedit.com`) in `us-east-1`.
  - ALB HTTPS origin (`alb-prod.vakedit.com`): AWS ACM wildcard cert in `ap-south-1`.
  - VPS `whisper.vakedit.com` origin: Let's Encrypt wildcard cert (`/etc/letsencrypt/live/vakedit.com/`, `DNS:*.vakedit.com, DNS:vakedit.com`).

---

## 3. VPS Nginx Routing (`103.158.239.152`)

Nginx configs are maintained in `vakedit-server/infrastructure/nginx/` and active under `/etc/nginx/`:

### A. `vakedit.com.conf` (`dev`, `staging`, and CloudFront `whisper` origin)

| Hostname | Path | Target | Notes |
| :--- | :--- | :--- | :--- |
| `dev.vakedit.com` | `/api/*`, `/actuator/*`, `/oauth2/*`, `/login/oauth2/*`, `/swagger-ui*`, `/v3/api-docs*`, `/privacy*` | `127.0.0.1:8301` (`vakedit_dev_api`) | `128M` upload limit, `180s` timeouts |
| `dev.vakedit.com` | `/whisper/`, `/whisper/api/` | `127.0.0.1:8101` / `8201` (`whisper_dev_*`) | `2048M` upload limit, unbuffered |
| `dev.vakedit.com` | `/` (`try_files $uri $uri/ /index.html`) | `/var/www/vakedit/dev/` | Kotlin/Wasm static files |
| `staging.vakedit.com` | `/api/*`, `/actuator/*`, `/oauth2/*`, `/login/oauth2/*`, `/swagger-ui*`, `/v3/api-docs*`, `/privacy*` | `127.0.0.1:8302` (`vakedit_staging_api`) | `128M` upload limit, `180s` timeouts |
| `staging.vakedit.com` | `/whisper/`, `/whisper/api/` | `127.0.0.1:8102` / `8202` (`whisper_staging_*`) | `2048M` upload limit, unbuffered |
| `staging.vakedit.com` | `/` (`try_files $uri $uri/ /index.html`) | `/var/www/vakedit/staging/` | Kotlin/Wasm static files |
| `whisper.vakedit.com`, `whisper-prod.vakedit.com` | `/whisper/`, `/whisper/api/` | `127.0.0.1:8103` / `8203` (`whisper_prod_*`) | CloudFront `/whisper/*` HTTPS origin |
| `whisper-staging.vakedit.com` | `/whisper/`, `/whisper/api/` | `127.0.0.1:8102` / `8202` | Direct Whisper Staging HTTPS origin |
| `whisper-dev.vakedit.com` | `/whisper/`, `/whisper/api/` | `127.0.0.1:8101` / `8201` | Direct Whisper Dev HTTPS origin |

### B. `shashankbisht.com` (`/etc/nginx/sites-available/shashankbisht.conf`)

| Hostname | Path | Upstream / Action | Target |
| :--- | :--- | :--- | :--- |
| `shashankbisht.com`, `www.shashankbisht.com` | `/` | `portfolio` | `127.0.0.1:3001–3003` |
| `shashankbisht.com`, `www.shashankbisht.com` | `/pdfeditor/`, `/pdfeditor/api/` | `pdfeditor_prod_*` | `127.0.0.1:8401` / `8402` |
| `shashankbisht.com`, `www.shashankbisht.com` | `/admin/db/` | `pgadmin` | `127.0.0.1:8080` (`X-Script-Name /admin/db`) |
| `shashankbisht.com`, `www.shashankbisht.com` | `/weshot*`, `/whisper*` | `301` / `308` redirects | Redirects to `https://vakedit.com/...` (and `dev`/`staging`) |

> [!NOTE]
> The VPS `/etc/nginx/` host also uses `/etc/nginx/conf.d/security.conf` and `websocket.conf` alongside `upstreams.conf`. When updating only VakEdit virtual host rules on the VPS, copy `sites-available/vakedit.com.conf`, run `sudo nginx -t && sudo systemctl reload nginx`, and leave `conf.d/security.conf`, `websocket.conf`, and `shashankbisht.conf` untouched.
