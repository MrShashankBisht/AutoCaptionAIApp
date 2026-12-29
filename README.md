# VakEdit — Kotlin Multiplatform Video Editor & Client Web App

VakEdit is a Kotlin Multiplatform (`Android`, `iOS`, `Desktop JVM`, `Web wasmJs`) video editor powered by a standalone **Kotlin Spring Boot 3.4** cloud-sync backend ([`MrShashankBisht/vakedit-server`](https://github.com/MrShashankBisht/vakedit-server)) and **Whisper Studio** ([`MrShashankBisht/shashank-whisper-studio`](https://github.com/MrShashankBisht/shashank-whisper-studio)).

> **Decoupled Backend Notice:** The Spring Boot API server, OpenTofu AWS infrastructure (`bootstrap`, `dns`, `app`), and VPS Nginx configuration are maintained in [`vakedit-server`](https://github.com/MrShashankBisht/vakedit-server). This repository owns the KMP client apps and the Kotlin/Wasm static web bundle (`composeApp/src/wasmJsMain`).

---

## Repository Modules

- `:core:domain`, `:core:designsystem`, `:core:database`, `:core:network`, `:core:media-engine` — Offline-first KMP domain, dark UI kit, Room (`SavedTextStyleEntity` + project sync metadata) / IndexedDB persistence, Ktor 3 cloud client (`Auth`, `Sync`, `TextStyles`, `Transcriptions`), and platform media engines
- `:feature:projects`, `:feature:editor`, `:preview-catalog`, `:composeApp` — KMP screens (Cloud Sign-In, Sync Now, Save Text Style, Auto Caption AI), interactive canvases, and 3-flavor Android (`development`, `staging`, `production`), iOS, Desktop, and Web (`wasmJs`) entry points

---

## Documentation Index

| Document | Description |
| :--- | :--- |
| [ARCHITECTURE_CONTRACT.md](ARCHITECTURE_CONTRACT.md) | Module boundaries, KMP ports, design tokens, and cloud architecture |
| [PROJECT_STATE.md](PROJECT_STATE.md) | Phase orchestration ledger and verification gates |
| [docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md](docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md) | Android-first MediaCodec, EGL/GLES, timeline, GPU effects, audio mixer, rollout gates, and known limitations |
| [docs/SERVER_DEPLOYMENT_AND_CICD.md](docs/SERVER_DEPLOYMENT_AND_CICD.md) | Hybrid AWS (`prod`) + VPS (`dev`/`staging`) deployment & GitFlow CI/CD guide |
| [docs/NGINX_AND_VAKEDIT_DOMAIN_GUIDE.md](docs/NGINX_AND_VAKEDIT_DOMAIN_GUIDE.md) | Route 53 DNS, CloudFront + S3 edge, and VPS Nginx domain/port routing matrix |
| [docs/SERVER_API_GUIDE.md](docs/SERVER_API_GUIDE.md) | `vakedit-server` REST API endpoints, Swagger UI links, `curl` examples, and RFC 7807 errors |
| [doc/vakedit_app_workflow.md](doc/vakedit_app_workflow.md) | End-to-end client code workflow & sequence diagrams |

---

## 3-Environment Hybrid Topology

| Branch | Environment | Public HTTPS URL | Web Frontend Hosting | Backend API & DB | Whisper Studio |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `development` | `dev` | `https://dev.vakedit.com` | VPS Nginx `/var/www/vakedit/dev/` | VPS Docker (`127.0.0.1:8301`) + local Postgres | VPS (`127.0.0.1:8101/8201`) |
| `staging` | `staging` | `https://staging.vakedit.com` | VPS Nginx `/var/www/vakedit/staging/` | VPS Docker (`127.0.0.1:8302`) + local Postgres | VPS (`127.0.0.1:8102/8202`) |
| `main` | `prod` | `https://vakedit.com` (`www.vakedit.com`) | AWS S3 + CloudFront (`E2Z730P9BM1OI2`) | AWS ECS Fargate + ALB + RDS PostgreSQL 16 (`ap-south-1`) | VPS via CloudFront -> `whisper.vakedit.com` (`8103/8203`) |

See [docs/SERVER_DEPLOYMENT_AND_CICD.md](docs/SERVER_DEPLOYMENT_AND_CICD.md) and [docs/NGINX_AND_VAKEDIT_DOMAIN_GUIDE.md](docs/NGINX_AND_VAKEDIT_DOMAIN_GUIDE.md) for deployment workflows and DNS/Nginx routing details.

---

## Build & Verification Quick Start

### Build Kotlin/Wasm Web Bundle
```bash
./gradlew :composeApp:wasmJsBrowserDistribution --no-daemon
```

### Android 3-Environment Flavors (`composeApp`)

| Branch | Android Flavor | Application ID | App Name | `BuildConfig.API_BASE_URL` |
| :--- | :--- | :--- | :--- | :--- |
| `development` | `development` | `com.vakedit.app.dev` | `VakEdit Dev` | `https://dev.vakedit.com` |
| `staging` | `staging` | `com.vakedit.app.staging` | `VakEdit Staging` | `https://staging.vakedit.com` |
| `main` | `production` | `com.vakedit.app` | `VakEdit` | `https://vakedit.com` |

```bash
# Build all 3 flavor Debug & Release APKs
./gradlew :composeApp:assembleDevelopmentDebug :composeApp:assembleStagingDebug :composeApp:assembleProductionDebug
./gradlew :composeApp:assembleDevelopmentRelease :composeApp:assembleStagingRelease :composeApp:assembleProductionRelease
```
