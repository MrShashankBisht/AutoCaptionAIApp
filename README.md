# VakEdit — Kotlin Multiplatform Video Editor & Cloud-Sync Server

VakEdit is a Kotlin Multiplatform (`Android`, `iOS`, `Desktop JVM`, `Web wasmJs`) video editor with an optional standalone **Kotlin Spring Boot 3.4.3** (`:server`) cloud-sync backend backed by **PostgreSQL 16** and **Flyway**.

---

## Repository Modules

- `:core:domain`, `:core:designsystem`, `:core:database`, `:core:network`, `:core:media-engine` — Offline-first KMP domain, dark UI kit, Room v2 (`SavedTextStyleEntity` + project sync metadata) / IndexedDB persistence, Ktor 3 cloud client (`Auth`, `Sync`, `TextStyles`, `Transcriptions`), and platform media engines
- `:feature:projects`, `:feature:editor`, `:preview-catalog`, `:composeApp` — KMP screens (with Cloud Sign-In, Sync Now, Save Text Style, and Auto Caption AI), interactive canvases, and 3-flavor Android (`development`, `staging`, `production`), iOS, Desktop, and Web entry points
- `:server` — Standalone **Kotlin Spring Boot + PostgreSQL 16** cloud-sync & Whisper Studio integration backend (Google/LinkedIn OAuth2, HS256 JWT + refresh token rotation, User Profile, JSON `VideoProject` CRUD with optimistic locking, `/api/v1/text-styles` CRUD, and `/api/v1/transcriptions/audio` multi-layer `EngineTimelineResponse` generation)

---

## Documentation Index

| Document | Description |
| :--- | :--- |
| [ARCHITECTURE_CONTRACT.md](ARCHITECTURE_CONTRACT.md) | Module boundaries, KMP ports, design tokens, and `:server` architecture (Section 9) |
| [PROJECT_STATE.md](PROJECT_STATE.md) | Phase orchestration ledger and verification gates |
| [docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md](docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md) | Android-first MediaCodec, EGL/GLES, timeline, GPU effects, audio mixer, rollout gates, and known limitations |
| [docs/SERVER_DEPLOYMENT_AND_CICD.md](docs/SERVER_DEPLOYMENT_AND_CICD.md) | Server-only Docker/Nginx deployment & 3-environment GitFlow CI/CD (`development` → `staging` → `main`) |
| [docs/SERVER_API_GUIDE.md](docs/SERVER_API_GUIDE.md) | `:server` REST API endpoints, Swagger UI links, `curl` examples, and RFC 7807 errors |
| [doc/vakedit_app_workflow.md](doc/vakedit_app_workflow.md) | End-to-end client code workflow & sequence diagrams |

---

## Server-Only Quick Start (`:server`)

### Run Tests (Unit, MockMvc, PostgreSQL 16 + Flyway)
```bash
./gradlew -PserverOnly=true :server:test --no-daemon
```

### Build & Run Server Stack via Docker Compose
```bash
cp .env.server.example .env
# Update POSTGRES_PASSWORD, DB_PASSWORD, JWT_SECRET, and OAuth2 credentials
docker compose -f infrastructure/docker/docker-compose.server.yml up -d --build
```

### 3-Environment Deployment & Smoke Verification
| Branch | Environment | Loopback Upstream | Public HTTPS Path |
| :--- | :--- | :--- | :--- |
| `development` | `dev` | `127.0.0.1:8301` | `https://www.shashankbisht.com/vakedit-dev/` |
| `staging` | `staging` | `127.0.0.1:8302` | `https://www.shashankbisht.com/vakedit-staging/` |
| `main` | `prod` | `127.0.0.1:8303` | `https://www.shashankbisht.com/vakedit/` |

See [docs/SERVER_DEPLOYMENT_AND_CICD.md](docs/SERVER_DEPLOYMENT_AND_CICD.md) for Nginx activation (`sudo bash scripts/apply-nginx.sh`), GitHub Actions CI/CD secrets, and smoke testing (`scripts/smoke-test-server.sh`).

---

## Android 3-Environment Flavors (`composeApp`)

| Branch | Android Flavor | Application ID | App Name | `BuildConfig.API_BASE_URL` |
| :--- | :--- | :--- | :--- | :--- |
| `development` | `development` | `com.vakedit.app.dev` | `VakEdit Dev` | `https://www.shashankbisht.com/vakedit-dev` |
| `staging` | `staging` | `com.vakedit.app.staging` | `VakEdit Staging` | `https://www.shashankbisht.com/vakedit-staging` |
| `main` | `production` | `com.vakedit.app` | `VakEdit` | `https://www.shashankbisht.com/vakedit` |

```bash
# Build all 3 flavor Debug & Release APKs
./gradlew :composeApp:assembleDevelopmentDebug :composeApp:assembleStagingDebug :composeApp:assembleProductionDebug
./gradlew :composeApp:assembleDevelopmentRelease :composeApp:assembleStagingRelease :composeApp:assembleProductionRelease
```
