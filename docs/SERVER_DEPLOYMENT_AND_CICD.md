# VakEdit Server — Multi-Environment Deployment & GitFlow CI/CD

This guide documents how only the `:server` module (Kotlin Spring Boot 3.4.3 + PostgreSQL 16 + Flyway) from the VakEdit Kotlin Multiplatform repository is isolated, containerized, routed behind Nginx, and continuously deployed across three isolated environments (`development` → `staging` → `production`).

---

## 1. GitFlow Promotion Model

```
feature/* ──PR + Server CI──▶ development ──PR + Server CI──▶ staging ──PR + Server CI──▶ main
                                   │                            │                         │
                                   ▼                            ▼                         ▼
                             /vakedit-dev/                /vakedit-staging/             /vakedit/
                            127.0.0.1:8301               127.0.0.1:8302            127.0.0.1:8303
```

### Server-Only Build Isolation
Because this repository contains Android, iOS, Desktop (`jvm("desktop")`), and Web (`wasmJs`) KMP modules alongside `:server`, server deployments isolate `:server` without downloading Android/Compose/JetBrains toolchains:
- **Docker builds:** [`infrastructure/docker/server.Dockerfile`](../infrastructure/docker/server.Dockerfile) copies only `gradlew`, `gradle/wrapper`, `gradle/libs.versions.toml`, `gradle.properties`, [`settings.server.gradle.kts`](../settings.server.gradle.kts), [`infrastructure/docker/build.server.gradle.kts`](../infrastructure/docker/build.server.gradle.kts), and `server/`.
- **Gradle CLI builds:** Pass `-PserverOnly=true` (`./gradlew -PserverOnly=true :server:test :server:bootJar`). Note: on Linux CI runners using standard Temurin JDK 17, `gradle/gradle-daemon-jvm.properties` is removed on the runner before invoking `./gradlew`.

---

## 2. Three-Environment Server Topology (`~/deployments/vakedit-server/`)

| Branch | Env | Server Path | Compose Project | Host Loopback | Public HTTPS Base URL |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `development` | `dev` | `~/deployments/vakedit-server/dev` | `vakedit-dev` | `127.0.0.1:8301` | `https://www.shashankbisht.com/vakedit-dev/` |
| `staging` | `staging` | `~/deployments/vakedit-server/staging` | `vakedit-staging` | `127.0.0.1:8302` | `https://www.shashankbisht.com/vakedit-staging/` |
| `main` | `prod` | `~/deployments/vakedit-server/prod` | `vakedit-prod` | `127.0.0.1:8303` | `https://www.shashankbisht.com/vakedit/` |

Each environment runs an isolated Docker Compose stack ([`infrastructure/docker/docker-compose.server.yml`](../infrastructure/docker/docker-compose.server.yml)) with:
- Its own PostgreSQL 16 container & persistent Docker volume (`${COMPOSE_PROJECT_NAME}_postgres_data`)
- Its own Docker bridge network (`${COMPOSE_PROJECT_NAME}_net`) and `extra_hosts: ["host.docker.internal:host-gateway"]` to reach host Whisper Studio APIs (`8201` dev, `8202` staging, `8203` prod)
- Its own `.env` (`chmod 600`) with distinct `JWT_SECRET`, `POSTGRES_PASSWORD`, `HOST_API_PORT`, OAuth2 client credentials, and `WHISPER_API_BASE_URL` / `WHISPER_API_KEY` (or `WHISPER_SERVICE_EMAIL` / `WHISPER_SERVICE_PASSWORD`).

---

## 3. Nginx Reverse Proxy Configuration

[`infrastructure/nginx/shashankbisht.com.nginx.conf`](../infrastructure/nginx/shashankbisht.com.nginx.conf) preserves all existing host services (`portfolio` on `3001–3003`, `pgadmin` on `8080`, `ollama_raw` on `11434`, and `whisper-dev`/`whisper-staging`/`whisper-prod` on `8101–8103` / `8201–8203`) and adds:
- `vakedit_dev_api` (`127.0.0.1:8301`) → `/vakedit-dev/`
- `vakedit_staging_api` (`127.0.0.1:8302`) → `/vakedit-staging/`
- `vakedit_prod_api` (`127.0.0.1:8303`) → `/vakedit/`

Each location forwards:
- `X-Forwarded-Proto https`
- `X-Forwarded-Host $host`
- `X-Forwarded-Port 443`
- `X-Forwarded-Prefix /vakedit[-dev|-staging]`
- `client_max_body_size 128M` (with `180s` read/send timeouts for audio uploads)

Spring Boot sets `server.forward-headers-strategy: framework` in [`server/src/main/resources/application.yml`](../server/src/main/resources/application.yml), ensuring Swagger UI (`/vakedit*/swagger-ui.html`, `/vakedit*/docs`) and OpenAPI (`/vakedit*/v3/api-docs`) automatically resolve the public subpath URL.

### Applying Nginx Configuration on the VPS
```bash
sudo bash /home/shashankbisht/deployments/vakedit-server/prod/scripts/apply-nginx.sh
```
The script backs up `/etc/nginx/nginx.conf`, copies the updated configuration, runs `nginx -t` (auto-restoring the backup on failure), and reloads Nginx.

---

## 4. GitHub Actions CI/CD Setup

### Workflows
1. **[`.github/workflows/server-ci.yml`](../.github/workflows/server-ci.yml)** (`Server CI`):
   - Triggers on `pull_request` and `push` to `development`, `staging`, `main`.
   - Job `server-test-and-jar`: runs `:server:test` on H2 PostgreSQL mode, runs `VakEditApiIntegrationTest` against a real `postgres:16-alpine` service container with Flyway `V1__init.sql`, and builds `:server:bootJar`.
   - Job `docker-and-nginx-validate`: builds `infrastructure/docker/server.Dockerfile`, validates `docker-compose.server.yml`, and runs `nginx -t` inside `nginx:1.27-alpine` against `infrastructure/nginx/shashankbisht.com.nginx.conf`.
2. **[`.github/workflows/server-cd.yml`](../.github/workflows/server-cd.yml)** (`Server CD`):
   - Triggers automatically on `workflow_run` when `Server CI` succeeds for a `push` to `development`, `staging`, or `main`, or manually via `workflow_dispatch` (`development | staging | production`).
   - Deploys over SSH by executing `~/deployments/vakedit-server/${ENV_ARG}/scripts/deploy-server.sh "${ENV_ARG}" "${SHA_ARG}"`.
3. **[`.github/workflows/android-ci.yml`](../.github/workflows/android-ci.yml)** (`Android & KMP CI`):
   - Triggers on `pull_request` and `push` to `development`, `staging`, `main`.
   - Runs KMP & Android unit tests (`:core:domain`, `:core:database`, `:core:network`, `:core:media-engine`, `:feature:projects`, `:feature:editor`, `:composeApp`) and builds Debug + Release APKs for all 3 Android flavors (`development`, `staging`, `production`).

### GitHub Environments, Secrets & Branch Protection
Create three GitHub Environments under **Settings → Environments**:
1. `development`
2. `staging`
3. `production` (recommended: require manual approval reviewers + restrict deployment branch to `main`)

Configure Repository Secrets under **Settings → Secrets and variables → Actions**:
- `SSH_HOST`: Server IP or hostname (`shashankbisht.com`)
- `SSH_PORT`: `22`
- `SSH_USER`: `shashankbisht`
- `SSH_PRIVATE_KEY`: Contents of `~/.ssh/github_actions_key` on the VPS

Recommended Branch Protection rules (**Settings → Branches**):
- **`main` & `staging`**: Require pull request before merging, require status checks (`Server Unit, MockMvc & PostgreSQL Integration Tests`, `Docker Build & Nginx Config Validation`), require branches to be up to date, disable force pushes/deletions.
- **`development`**: Require status checks to pass before merging, disable force pushes/deletions.

---

## 5. Manual Server Provisioning, Smoke Tests & Rollback

### Provisioning a Deployment Directory
```bash
mkdir -p ~/deployments/vakedit-server
git clone --branch development git@github.com:MrShashankBisht/AutoCaptionAIApp.git ~/deployments/vakedit-server/dev
cp ~/deployments/vakedit-server/dev/.env.server.example ~/deployments/vakedit-server/dev/.env
chmod 600 ~/deployments/vakedit-server/dev/.env
# Fill in strong POSTGRES_PASSWORD, DB_PASSWORD, JWT_SECRET (openssl rand -hex 32), and OAuth2 credentials
bash ~/deployments/vakedit-server/dev/scripts/deploy-server.sh dev
```
*(Repeat for `staging` on branch `staging` with `HOST_API_PORT=8302`, and `prod` on branch `main` with `HOST_API_PORT=8303`.)*

### Running End-to-End Smoke Tests
```bash
bash scripts/smoke-test-server.sh dev --with-db-e2e
bash scripts/smoke-test-server.sh staging --with-db-e2e
bash scripts/smoke-test-server.sh prod --with-db-e2e
```

### Pre-Deploy Backups & Automatic Rollback
`scripts/deploy-server.sh` automatically:
1. Waits for PostgreSQL health before cutover.
2. Takes a gzipped `pg_dump` backup into `~/deployments/vakedit-server/<env>/backups/` (retaining the latest 10).
3. Verifies `/`, `/actuator/health`, `/actuator/health/readiness`, and `/v3/api-docs` return HTTP `200`.
4. Automatically rolls back to `.last_good_sha` if image build, compose startup, or the health gate fails.

### Restoring a Backup
```bash
gunzip -c ~/deployments/vakedit-server/prod/backups/pre_deploy_prod_<sha>_<ts>.sql.gz | \
  docker compose -p vakedit-prod -f ~/deployments/vakedit-server/prod/infrastructure/docker/docker-compose.server.yml \
  exec -T postgres psql -U vakedit -d vakedit
```
