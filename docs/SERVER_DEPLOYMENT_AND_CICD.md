# VakEdit — Hybrid AWS (`prod`) + VPS (`dev`/`staging`) Deployment & CI/CD

VakEdit uses a **decoupled, hybrid architecture** across two GitHub repositories:
- **`MrShashankBisht/AutoCaptionAIApp`** (this repo): Builds KMP clients (Android, iOS, Desktop, Kotlin/Wasm web) and deploys the **Kotlin/Wasm web bundle** (`dev`/`staging` -> VPS `/var/www/vakedit/{dev,staging}/`, `prod` -> AWS S3 + CloudFront).
- **`MrShashankBisht/vakedit-server`**: Owns the standalone Spring Boot 3.4 API server, OpenTofu AWS IaC (`bootstrap`, `dns`, `app`), VPS Nginx configs, and deploys the **API backend** (`dev`/`staging` -> VPS Docker Compose, `prod` -> AWS ECR + ECS Fargate + RDS PostgreSQL 16).

---

## 1. GitFlow Promotion & Target Matrix

```text
feature/* ─PR + CI─▶ development ──▶ VPS dev (103.158.239.152)       -> https://dev.vakedit.com
                       │
                       ▼
                     staging     ──▶ VPS staging (103.158.239.152)   -> https://staging.vakedit.com
                       │
                       ▼
                      main       ──▶ AWS prod (ap-south-1)           -> https://vakedit.com
```

| Branch | Env | Web Deployment Target | API Deployment Target | Public URL |
| :--- | :--- | :--- | :--- | :--- |
| `development` | `dev` | VPS `/var/www/vakedit/dev/` (Nginx static) | VPS `~/deployments/vakedit-server/dev` (`127.0.0.1:8301`) | `https://dev.vakedit.com` |
| `staging` | `staging` | VPS `/var/www/vakedit/staging/` (Nginx static) | VPS `~/deployments/vakedit-server/staging` (`127.0.0.1:8302`) | `https://staging.vakedit.com` |
| `main` | `prod` | AWS S3 (`vakedit-server-prod-web-072337754012`) + CloudFront (`E2Z730P9BM1OI2`) | AWS ECS Fargate (`vakedit-server-prod-service`) + RDS (`ap-south-1`) | `https://vakedit.com` |

---

## 2. Workflows in `AutoCaptionAIApp`

1. **[`.github/workflows/_reusable-ci.yml`](../.github/workflows/_reusable-ci.yml)**:
   - Runs KMP & Android unit tests (`:core:*`, `:feature:*`, `:composeApp`).
   - Builds the Kotlin/Wasm production bundle (`./gradlew :composeApp:wasmJsBrowserDistribution`) and uploads artifact `vakedit-web-dist-<env>`.
   - Builds Debug & Release APKs for `development`, `staging`, and `production`.
2. **[`.github/workflows/_reusable-deploy.yml`](../.github/workflows/_reusable-deploy.yml)** (VPS Web Deploy for `development` & `staging`):
   - Downloads `vakedit-web-dist-<env>`, unpacks it over multiplexed OpenSSH, and atomically updates `/var/www/vakedit/{dev,staging}/` via `rsync --delete`.
   - Verifies live `https://<env>.vakedit.com/` (HTML), `/sw.js`, `/privacy-policy`, `/api/v1/info`, and `/actuator/health/readiness`.
3. **[`.github/workflows/_reusable-aws-deploy.yml`](../.github/workflows/_reusable-aws-deploy.yml)** (AWS S3 + CloudFront Deploy for `main` / `prod`):
   - Authenticates to AWS via GitHub OIDC (`vakedit-web-github-actions-deploy` role, no static keys).
   - Syncs hashed `.wasm`/`.js`/asset files with `public, max-age=31536000, immutable`, uploads `index.html`, `sw.js`, `manifest.json` with `no-cache, no-store, must-revalidate`, invalidates CloudFront (`/*`), and verifies `https://vakedit.com`.

### Service Worker (`sw.js`) Routing Rule
[`composeApp/src/wasmJsMain/resources/sw.js`](../composeApp/src/wasmJsMain/resources/sw.js) explicitly bypasses caching for dynamic backend and Whisper routes on the same origin:
`/^\/(api|actuator|oauth2|login\/oauth2|swagger-ui|v3\/api-docs|privacy(-policy)?|whisper)(\/|$)/`

---

## 3. GitHub Variables & Secrets

### `AutoCaptionAIApp`
- **Repository Variables**:
  - `DEPLOY_TARGET_PROD` = `aws` (keeps `development` and `staging` on VPS; routes `main` to S3/CloudFront)
  - `AWS_REGION` = `ap-south-1`
- **`development` / `staging` Environment Secrets**: `SSH_HOST` (`103.158.239.152`), `SSH_PORT` (`22`), `SSH_USER` (`shashankbisht`), `SSH_PRIVATE_KEY`
- **`production` Environment**:
  - Secret: `AWS_DEPLOY_ROLE_ARN` = `arn:aws:iam::072337754012:role/vakedit-web-github-actions-deploy`
  - Variable: `AWS_PUBLIC_URL` = `https://vakedit.com`

### `vakedit-server`
- See [`vakedit-server/docs/AWS_DEPLOYMENT.md`](https://github.com/MrShashankBisht/vakedit-server/blob/development/docs/AWS_DEPLOYMENT.md) for OpenTofu stacks (`bootstrap`, `dns`, `app`), ECR + ECS Fargate deploys, and `scripts/smoke-test-server.sh` verification on VPS `dev`/`staging`.
