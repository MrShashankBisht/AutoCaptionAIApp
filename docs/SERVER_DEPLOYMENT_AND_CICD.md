# VakEdit — Hybrid AWS (`prod`) + VPS (`dev`/`staging`) Deployment & CI/CD

VakEdit uses a **decoupled, hybrid architecture** across two GitHub repositories:
- **`MrShashankBisht/AutoCaptionAIApp`** (this repo): Builds KMP clients (Android, iOS, Desktop, Kotlin/Wasm web) and deploys the **Kotlin/Wasm web bundle** (`dev`/`staging` -> VPS `/var/www/vakedit/{dev,staging}/`, `prod` -> AWS S3 + CloudFront).
- **`MrShashankBisht/vakedit-server`**: Owns the standalone Spring Boot 3.4 API server, OpenTofu AWS IaC (`bootstrap`, `dns`, `app`), VPS Nginx configs, and deploys the **API backend** (`dev`/`staging` -> VPS Docker Compose, `prod` -> AWS ECR + ECS Fargate + RDS PostgreSQL 16).

---

## 1. GitFlow Promotion & Target Matrix

```text
feature/* ─PR + CI─▶ development  (CI only)
                       │
                       ▼
                     staging     ──▶ CI + Auto Version Bump + Google Play Closed Testing (com.vakedit.app)
                       │
                       ▼
                      main       (CI only)
```

> **Note:** Automatic VPS/AWS CD jobs have been removed from `development`, `staging`, and `main`. Automatic CD runs **only on `push` to `staging`** to publish signed `.aab` builds to Google Play Console Closed Testing (`alpha`). See [`docs/PLAY_STORE_CLOSED_TEST_CD.md`](./PLAY_STORE_CLOSED_TEST_CD.md).

---

## 2. Workflows in `AutoCaptionAIApp`

1. **[`.github/workflows/_reusable-ci.yml`](../.github/workflows/_reusable-ci.yml)**:
   - Runs KMP & Android unit tests (`:core:*`, `:feature:*`, `:composeApp`) and `:server` / Docker / Nginx checks.
   - Builds the Kotlin/Wasm production bundle and 3-flavor Android APKs.
2. **[`.github/workflows/_reusable-play-closed-test.yml`](../.github/workflows/_reusable-play-closed-test.yml)** (`staging` push only):
   - Queries Play Console (`com.vakedit.app`) for the highest existing `versionCode`, auto-increments `versionCode` & patch `versionName` in `gradle.properties`, builds a signed `bundleProductionRelease` `.aab`, uploads it to Google Play Closed Testing (`alpha` / `vars.PLAY_CLOSED_TEST_TRACK`), and commits the bumped version (`[skip ci]`).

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
