Use /goal and execute the full overnight end-to-end implementation in `/home/shashankbisht/.gemini/antigravity/scratch/AutoCaptionAIApp` without stopping until every test, Android flavor APK build, server deployment, and documentation update passes with exit code 0.

Read these repository files first:
1. `ARCHITECTURE_CONTRACT.md`
2. `PROJECT_STATE.md`
3. `docs/OVERNIGHT_WHISPER_ANDROID_PLAN.md`
4. `agent/workflows/phase-11-whisper-sync-android.md`
5. `docs/SERVER_DEPLOYMENT_AND_CICD.md`
6. `docs/SERVER_API_GUIDE.md`

Execute the full scope autonomously:

1. **VakEdit `:server` Whisper Studio Integration & Text Style Sync (`server/`):**
   - Integrate with the Whisper Studio API (`https://www.shashankbisht.com/whisper/api/v1/docs`; locally `http://host.docker.internal:8201/api/v1` for dev, `8202` for staging, `8203` for prod) using `X-API-Key` (`WHISPER_API_KEY`) or JWT login fallback.
   - Add Flyway `V2__whisper_captions_and_styles.sql` with `user_text_styles` and `transcription_jobs`.
   - Implement `WhisperStudioClient` (`POST /api/v1/files/upload`, `POST /api/v1/transcriptions` with `word_timestamps_enabled=true`, `GET /api/v1/transcriptions/{job_id}`, `GET /api/v1/segments/by-result/{result_id}`).
   - Implement `CaptionTimelineMapper` mapping Whisper segments + word timestamps into multi-layer `EngineTimelineResponse` JSON (`trackLane = 0` sentence captions, `trackLane = 1` word/karaoke captions, `trackLane = 2` optional top hook/speaker layer) styled with the selected `TextStylePreset` or saved `UserTextStyleEntity`.
   - Expose `/api/v1/text-styles` CRUD and `/api/v1/transcriptions/audio` (multipart upload -> `202 Accepted`) + `GET /api/v1/transcriptions/{id}` + `GET /api/v1/transcriptions`.
   - Configure multipart upload limits (`100MB` in Spring Boot, `128M` in `infrastructure/nginx/shashankbisht.com.nginx.conf`) and `extra_hosts: ["host.docker.internal:host-gateway"]` in `infrastructure/docker/docker-compose.server.yml`.
   - Write comprehensive unit, MockRestServiceServer, MockMvc, and real PostgreSQL 16 integration tests.

2. **Android 3-Environment Flavors (`development`, `staging`, `main`) & Permissions (`composeApp/`):**
   - Configure `buildFeatures.buildConfig = true` and `productFlavors` (`development`, `staging`, `main`) in `composeApp/build.gradle.kts` pointing to:
     - `development` -> `https://www.shashankbisht.com/vakedit-dev` (`com.vakedit.app.dev`, `"VakEdit Dev"`)
     - `staging` -> `https://www.shashankbisht.com/vakedit-staging` (`com.vakedit.app.staging`, `"VakEdit Staging"`)
     - `main` -> `https://www.shashankbisht.com/vakedit` (`com.vakedit.app`, `"VakEdit"`)
   - Enable `INTERNET` and `ACCESS_NETWORK_STATE` in `composeApp/src/androidMain/AndroidManifest.xml`.

3. **KMP / Android App Full API Integration (`:core:domain`, `:core:network`, `:core:database`, `:feature:projects`, `:feature:editor`, `:composeApp`):**
   - Add Ktor 3 multiplatform HTTP client (`OkHttp` on Android/Desktop, `Darwin` on iOS, `Js` on wasmJs) + `SessionTokenStore` with automatic JWT refresh.
   - Connect Google & LinkedIn OAuth2 login, User Profile, and Project Cloud Sync (delta `updatedAfter` + `expectedVersion` optimistic locking) while keeping offline editing working when logged out.
   - Upgrade `VakEditDatabase` to v2 (`MIGRATION_1_2`) with `SavedTextStyleEntity` + `SavedTextStyleDao` + project cloud sync metadata so custom text styles are persisted locally and synced via `/api/v1/text-styles`.
   - Add "Save Style", saved style chips, and "Auto Caption (AI)" in `TextPanel` + `EditorViewModel`: extract audio locally via `AudioExtractorPort`, upload to `/api/v1/transcriptions/audio`, poll status, and apply the multi-layer `EngineTimelineResponse` via `ApplyEngineTimelineUseCase` so multiple `TextLayer` tracks render and persist in `TimelineCanvas` and `TextOverlayCanvas`.

4. **Verification, CI/CD & Rollout (`development` -> `staging` -> `main`):**
   - Run `:server:test :server:bootJar` + live PostgreSQL 16 tests + `nginx -t` + `docker compose config -q`.
   - Run all KMP/Android unit tests and build debug + release APKs for ALL 3 flavors (`development`, `staging`, `main`), verifying each flavor's `BuildConfig.API_BASE_URL` and merged manifest.
   - Add `.github/workflows/android-ci.yml` for all 3 flavors and keep `.github/workflows/server-ci.yml` & `server-cd.yml` green.
   - Update all documentation (`ARCHITECTURE_CONTRACT.md`, `PROJECT_STATE.md`, `README.md`, `docs/SERVER_API_GUIDE.md`, `docs/SERVER_DEPLOYMENT_AND_CICD.md`) with exact verified test counts and build outputs.
   - Commit and push cleanly across `development`, `staging`, and `main`, deploy the updated server to `~/deployments/vakedit-server/{dev,staging,prod}`, and run `scripts/smoke-test-server.sh <env> --with-db-e2e` on all 3 environments.
