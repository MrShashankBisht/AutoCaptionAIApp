---
description: Phase 11 - Integrate Whisper Studio API into :server, connect KMP/Android app (Auth, Sync, Multi-Layer Captions, Text Styles), add 3 Android product flavors (development, staging, main), test, and deploy across dev -> staging -> prod
---

# PHASE 11: WHISPER INTEGRATION, CLOUD SYNC, TEXT STYLES & 3-FLAVOR ANDROID APP

Read `ARCHITECTURE_CONTRACT.md`, `PROJECT_STATE.md`, `docs/OVERNIGHT_WHISPER_ANDROID_PLAN.md`, and `docs/SERVER_DEPLOYMENT_AND_CICD.md` first. Do not stop until every build, test, deployment, and documentation gate passes with exit code `0`.

---

## STEP 1: `:server` — Flyway V2, Whisper Integration, Multi-Layer Captions & Text Styles

1. **Database Migration (`server/src/main/resources/db/migration/V2__whisper_captions_and_styles.sql`):**
   - Add `user_text_styles` table (UUID PK, `user_id` FK `ON DELETE CASCADE`, `name`, `font_id`, `font_size_sp`, `letter_spacing_em`, `line_height_multiplier`, `alignment`, `text_color_argb`, `border_color_argb`, `has_shadow`, `opacity`, `scale`, `default_track_lane`, `animation_preset`, `created_at`, `updated_at`, `deleted_at`).
   - Add `transcription_jobs` table (UUID PK, `user_id` FK `ON DELETE CASCADE`, `project_id` nullable FK, `whisper_job_id`, `whisper_media_file_id`, `whisper_result_id`, `status`, `language_mode`, `detected_language`, `caption_mode`, `style_preset`, `text_style_id`, `engine_timeline_json` `JSONB`, `error_message`, `created_at`, `updated_at`).
   - Add JPA entities, repositories, and DTOs (`TextStyleDtos.kt`, `TranscriptionDtos.kt`).

2. **Whisper Studio API Client (`WhisperStudioClient`):**
   - Parameterize via `vakedit.whisper`: `base-url` (`WHISPER_API_BASE_URL`), `api-key` (`WHISPER_API_KEY`), `service-email`/`service-password` optional fallback, `default-model` (`WHISPER_DEFAULT_MODEL`), `timeout-seconds`.
   - Implement using `RestClient`:
     - `POST /files/upload` (`multipart/form-data` `file` + optional `project_id`, header `X-API-Key`)
     - `POST /transcriptions` (`media_file_id`, `language_mode`, `word_timestamps_enabled=true`, `vad_enabled=true`, `Idempotency-Key`)
     - `GET /transcriptions/{job_id}` (extract `status`, `stage`, `progress_pct`, `result.id`, `result.detected_language`)
     - `GET /segments/by-result/{result_id}` (extract segments & word timestamps)

3. **Multi-Layer Caption Mapper (`CaptionTimelineMapper`):**
   - Map Whisper segments + word timestamps into `EngineTimelineResponse` JSON (`schemaVersion = 1`):
     - `trackLane = 0`: sentence/phrase `TextLayer` items (`offsetYNorm = 0.80f`)
     - `trackLane = 1`: word/karaoke `TextLayer` items (`offsetYNorm = 0.68f`)
     - `trackLane = 2`: optional speaker/header `TextLayer` (`offsetYNorm = 0.18f`)
   - Apply chosen `TextStylePreset` or `UserTextStyleEntity`. Ensure `endMs > startMs >= 0` for every layer.

4. **Controllers & Limits:**
   - `TextStyleController` (`/api/v1/text-styles`: `GET`, `POST`, `PUT /{id}`, `DELETE /{id}`).
   - `TranscriptionController` (`/api/v1/transcriptions/audio` returning `202 Accepted`, `GET /api/v1/transcriptions/{id}`, `GET /api/v1/transcriptions`).
   - Configure `spring.servlet.multipart.max-file-size: 100MB` and `max-request-size: 100MB`.
   - Update `infrastructure/nginx/shashankbisht.com.nginx.conf` `client_max_body_size 128M` for `/vakedit`, `/vakedit-staging`, `/vakedit-dev`.
   - Update `infrastructure/docker/docker-compose.server.yml` (`extra_hosts: ["host.docker.internal:host-gateway"]`) and `.env.server.example`.

5. **Server Verification Gate:**
   - Add unit + MockRestServiceServer + MockMvc + PostgreSQL 16 tests covering Whisper upload/poll/mapping, multi-layer `trackLane` output, and `/api/v1/text-styles` CRUD.
   - Run `./gradlew -PserverOnly=true :server:test :server:bootJar` and live PostgreSQL 16 tests.

---

## STEP 2: Android Flavors (`development`, `staging`, `main`) & Network Permissions

1. Update `composeApp/build.gradle.kts`:
   - Enable `buildFeatures { buildConfig = true }`.
   - Add `flavorDimensions += "env"` and `productFlavors`:
     - `development`: `.dev`, `"VakEdit Dev"`, `API_BASE_URL = "https://www.shashankbisht.com/vakedit-dev"`, `ENV_NAME = "development"`
     - `staging`: `.staging`, `"VakEdit Staging"`, `API_BASE_URL = "https://www.shashankbisht.com/vakedit-staging"`, `ENV_NAME = "staging"`
     - `main`: `com.vakedit.app`, `"VakEdit"`, `API_BASE_URL = "https://www.shashankbisht.com/vakedit"`, `ENV_NAME = "production"`
2. Update `composeApp/src/androidMain/AndroidManifest.xml`:
   - Add `<uses-permission android:name="android.permission.INTERNET" />` and `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />` (remove `tools:node="remove"`).
3. Bind `AppEnvironmentConfig` in Koin across Android (`BuildConfig`), Desktop, iOS, and Web.

---

## STEP 3: KMP Networking, OAuth2 Login, Cloud Sync, Saved Text Styles & Auto-Caption UI

1. **Networking & Auth (`:core:network` or `:core:cloud` + `:core:domain` ports):**
   - Add Ktor 3 client dependencies (`ktor-client-core`, `okhttp`, `darwin`, `js`, `content-negotiation`, `kotlinx-serialization-json`) to `gradle/libs.versions.toml`.
   - Implement `AuthApiClient` (`oauth/{provider}`, `refresh`, `logout`), `UserProfileApiClient` (`users/me`), `ProjectSyncApiClient` (`/api/v1/projects`), `TextStyleApiClient` (`/api/v1/text-styles`), `TranscriptionApiClient` (`/api/v1/transcriptions`).
   - Implement `SessionTokenStore` with automatic JWT refresh on `401`.
2. **Local Persistence (`:core:database` v2):**
   - Add `SavedTextStyleEntity` + `SavedTextStyleDao` + `SyncMetadata` fields on `ProjectEntity`.
   - Increment `VakEditDatabase` version to `2` with `MIGRATION_1_2` and add Room migration + repository tests.
3. **UI & ViewModels (`:feature:projects` & `:feature:editor`):**
   - **Account & Cloud Sync (`ProjectsDashboardScreen` & `ProjectsViewModel`):** Google/LinkedIn login dialog/flow, profile status, and `Sync Now` (push dirty local projects, pull `updatedAfter` remote projects, resolve version conflicts cleanly). Offline mode remains fully functional when logged out.
   - **Saved Text Styles (`TextPanel` & `EditorViewModel`):** "Save Style" button on selected `TextLayer`, saved style chips alongside `TextStylePreset`s, delete custom style, and sync with `/api/v1/text-styles`.
   - **Auto-Caption AI (`TextPanel` & `EditorViewModel`):** "Auto Caption (AI)" button extracts audio via `AudioExtractorPort`, uploads to `/api/v1/transcriptions/audio`, polls `/api/v1/transcriptions/{id}`, and applies multi-layer `EngineTimelineResponse` via `ApplyEngineTimelineUseCase` (`trackLane = 0, 1, 2`).

---

## STEP 4: Full Testing, 3-Flavor Android Builds, CI/CD & Rollout (`development` → `staging` → `main`)

1. Run KMP & Android unit tests:
   - `./gradlew :core:domain:jvmTest :core:database:testDevelopmentDebugUnitTest :core:network:testDevelopmentDebugUnitTest :feature:projects:testDevelopmentDebugUnitTest :feature:editor:testDevelopmentDebugUnitTest`
2. Build all 3 Android flavor APKs (debug & release):
   - `./gradlew :composeApp:assembleDevelopmentDebug :composeApp:assembleStagingDebug :composeApp:assembleMainDebug`
   - `./gradlew :composeApp:assembleDevelopmentRelease :composeApp:assembleStagingRelease :composeApp:assembleMainRelease`
   - Verify `BuildConfig.API_BASE_URL` and merged `AndroidManifest.xml` for every flavor.
3. Add Android CI workflow (`.github/workflows/android-ci.yml`) building/testing all 3 flavors; keep `.github/workflows/server-ci.yml` passing.
4. Update `ARCHITECTURE_CONTRACT.md`, `PROJECT_STATE.md`, `README.md`, `docs/SERVER_API_GUIDE.md`, and `docs/SERVER_DEPLOYMENT_AND_CICD.md` with observed results and endpoints.
5. Commit and push `development` → `staging` → `main`, deploy all 3 server environments on the VPS, and run `scripts/smoke-test-server.sh <env> --with-db-e2e` on `dev`, `staging`, and `prod`.
