# Overnight Plan — Whisper API Integration, Cloud Sync, Text Styles & 3-Flavor Android App

This document is the full technical specification for executing Phase 11 overnight via `/goal` using [agent/workflows/phase-11-whisper-sync-android.md](../agent/workflows/phase-11-whisper-sync-android.md) and [agent/prompts/overnight_whisper_android_prompt.md](../agent/prompts/overnight_whisper_android_prompt.md).

---

## 1. End-to-End Architecture

```
Android App (development / staging / main flavors)
  │
  ├── OAuth2 Login (Google / LinkedIn) ──▶ VakEdit :server (/api/v1/auth/oauth/{provider})
  ├── Project Cloud Sync (JSONB + Lock) ──▶ VakEdit :server (/api/v1/projects)
  ├── Custom Text Styles CRUD & Sync    ──▶ VakEdit :server (/api/v1/text-styles)
  └── Audio Upload & Auto-Captions      ──▶ VakEdit :server (/api/v1/transcriptions/audio)
                                                │
                                                ▼ (X-API-Key / Bearer)
                                       Whisper Studio FastAPI
                                 (https://www.shashankbisht.com/whisper[-dev|-staging]/api/v1)
                                   1. POST /api/v1/files/upload
                                   2. POST /api/v1/transcriptions (word_timestamps_enabled=true)
                                   3. GET  /api/v1/transcriptions/{job_id}
                                   4. GET  /api/v1/segments/by-result/{result_id}
                                                │
                                                ▼
                                       CaptionTimelineMapper
                                   ──▶ Multi-layer EngineTimelineResponse (trackLane 0, 1, 2)
                                   ──▶ ApplyEngineTimelineUseCase in Android EditorViewModel
```

---

## 2. Whisper Studio API Contract (Verified Against `/api/v1/openapi.json`)

- **Swagger Docs:** `https://www.shashankbisht.com/whisper/api/v1/docs`
- **Auth Header:** `X-API-Key: ws_live_<secret>` (or `Authorization: Bearer <token>` from `POST /api/v1/auth/login`)
- **Step 1 — Upload Audio:** `POST /api/v1/files/upload` (`multipart/form-data`, field `file`, optional `project_id`) → returns `MediaFileResponse` (`id`, `sha256_hash`, `duration_sec`, `status`)
- **Step 2 — Submit Job:** `POST /api/v1/transcriptions` (`Idempotency-Key` header, JSON `{ "media_file_id": "<uuid>", "language_mode": "auto", "word_timestamps_enabled": true, "vad_enabled": true, "condition_on_previous_text": false }`) → returns `TranscriptionJobResponse` (`id`, `status`)
- **Step 3 — Poll Job:** `GET /api/v1/transcriptions/{job_id}` → returns `TranscriptionJobDetailResponse` (`status`, `stage`, `progress_pct`, `result: { id, detected_language, full_text, ... }`)
- **Step 4 — Fetch Segments & Words:** `GET /api/v1/segments/by-result/{result_id}` → returns `List<TranscriptSegmentResponse>` with `start_sec`, `end_sec`, `text`, and `words: List<TranscriptWordResponse>` (`word`, `start_sec`, `end_sec`, `probability`)

---

## 3. Environment Matrix (Server + Whisper + Android Flavors)

| Env | Git Branch | Android Flavor | Android App ID | VakEdit Server URL | Whisper API URL |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Development** | `development` | `development` | `com.vakedit.app.dev` | `https://www.shashankbisht.com/vakedit-dev` (`8301`) | `http://host.docker.internal:8201/api/v1` |
| **Staging** | `staging` | `staging` | `com.vakedit.app.staging` | `https://www.shashankbisht.com/vakedit-staging` (`8302`) | `http://host.docker.internal:8202/api/v1` |
| **Production** | `main` | `main` | `com.vakedit.app` | `https://www.shashankbisht.com/vakedit` (`8303`) | `http://host.docker.internal:8203/api/v1` |

---

## 4. Multi-Layer Text Timeline & Style Persistence

VakEdit `:core:domain` already provides:
- `TextLayer` (`trackLane: Int`, `fontId`, `fontSizeSp`, `letterSpacingEm`, `lineHeightMultiplier`, `alignment`, `textColorArgb`, `borderColorArgb`, `hasShadow`, `opacity`, `offsetXNorm`, `offsetYNorm`, `scale`, `rotationDeg`, `keyframes`, `isLocked`)
- `EngineTimelineResponse` (`captions`, `textLayers`, `EngineTextStyle` with `trackLane`)
- `ApplyEngineTimelineUseCase` (`applyToProject(project, response, EngineApplyMode.MERGE)`)

`CaptionTimelineMapper` on `:server` populates multiple `trackLane` layers in `EngineTimelineResponse.textLayers`:
- **Track 0 (`trackLane = 0`):** Phrase/sentence captions (`offsetYNorm = 0.80f`)
- **Track 1 (`trackLane = 1`):** Word/karaoke highlight layers (`offsetYNorm = 0.68f`)
- **Track 2 (`trackLane = 2`, optional):** Top-frame hook/speaker header (`offsetYNorm = 0.18f`)

Custom text styles are persisted in:
- **PostgreSQL (`user_text_styles`)** via `/api/v1/text-styles`
- **Room KMP (`SavedTextStyleEntity`, `VakEditDatabase` v2 with `MIGRATION_1_2`)** on Android/Desktop/iOS and IndexedDB on Web
- **Editor `TextPanel`:** "Save Style", one-tap preset + custom style chips, and "Auto Caption (AI)" multi-layer generation.

---

## 5. Verification Checklist Before Morning Completion

1. `:server:test` + live PostgreSQL 16 Flyway (`V1__init.sql` + `V2__whisper_captions_and_styles.sql`) tests pass (`0` skipped/failed).
2. `docker compose -f infrastructure/docker/docker-compose.server.yml config -q` and `nginx -t` pass.
3. Live `dev`, `staging`, `prod` server stacks pass `scripts/smoke-test-server.sh <env> --with-db-e2e` including text style CRUD and Whisper transcription job mocking/integration.
4. KMP & Android unit tests pass across `:core:domain`, `:core:database`, `:core:network`, `:feature:projects`, `:feature:editor`.
5. All 3 Android flavors compile and package cleanly (`assembleDevelopmentDebug`, `assembleStagingDebug`, `assembleMainDebug`, and release variants) with verified `BuildConfig.API_BASE_URL` and `INTERNET` permission in merged manifests.
6. All documentation (`ARCHITECTURE_CONTRACT.md`, `PROJECT_STATE.md`, `README.md`, `docs/SERVER_API_GUIDE.md`, `docs/SERVER_DEPLOYMENT_AND_CICD.md`) updated and committed across `development` → `staging` → `main`.
