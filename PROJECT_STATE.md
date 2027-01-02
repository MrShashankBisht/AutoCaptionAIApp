# VakEdit KMP — Project State & Orchestration Ledger

> **Current Phase:** Phase 12 In Progress — **Android-First Advanced Preview Engine**
> **Last Updated:** 2026-12-22

---

## 1. Phase Orchestration Status Board

| Phase | Workflow | Status | Verification Gate | Exit Code |
| :--- | :--- | :--- | :--- | :--- |
| **Phase 1** | `/phase-1-blueprint` — Figma Inspection, `ARCHITECTURE_CONTRACT.md` & `PROJECT_STATE.md` | **DONE** | Figma tokens & 15-screen inventory extracted; contracts authored | `N/A` |
| **Phase 2** | `/phase-2-domain` — Gradle Multi-Module Scaffold & Pure Kotlin `:core:domain` + Unit Tests | **DONE (JVM + iOS Klib)** | `./gradlew :core:domain:jvmTest` (18/18 passed); iOS `.klib` targets compiled | `0` (`jvmTest`) |
| **Phase 3** | `/phase-3-designsystem` — `:core:designsystem` Dark UI Kit & `:preview-catalog` | **DONE** | `./gradlew :core:designsystem:assembleDebug :preview-catalog:assembleDebug` + `compileKotlinIosSimulatorArm64` (zero warnings) | `0` |
| **Phase 4** | `/phase-4-canvases` — Timeline, Bezier Speed Curve & Text Gesture Canvases | **DONE** | `./gradlew :feature:editor:assembleDebug :preview-catalog:assembleDebug` + `compileKotlinIosSimulatorArm64` (zero warnings) | `0` |
| **Phase 5** | `/phase-5-engine` — Room KMP (`:core:database`) & Media3/AVFoundation (`:core:media-engine`) | **DONE** | `./gradlew :core:database:assembleDebug :core:media-engine:assembleDebug` + `testDebugUnitTest` (4/4 passed) | `0` |
| **Phase 6** | `/phase-6-assembly` — Full Screen Assembly, Koin DI & Senior Security Audit | **DONE** | `./gradlew check assembleDebug :composeApp:compileKotlinIosSimulatorArm64` (iOS test binary linking excluded: host `iphonesimulator` SDK missing via `xcrun`) | `0` |
| **Phase 7** | Feature Expansion — Multi-Video Overlays, Multi-Audio Editing, Blocking Loader, Keyframes & App Name Removal | **DONE** | `./gradlew :core:domain:jvmTest :core:database:testDebugUnitTest :core:media-engine:testDebugUnitTest :feature:projects:testDebugUnitTest :feature:editor:testDebugUnitTest :composeApp:assembleDebug :preview-catalog:assembleDebug :composeApp:compileKotlinIosSimulatorArm64` | `0` |
| **Phase 8** | Improvements & Bug Fixes — Track/Item Icons, Engine JSON Data Flow (`EngineTimelineResponse`), Item Locking (`isLocked`), Trim Handle Anchoring, Play Transport Reliability, Single Timeline Selection, Overlay Speed, Base Video Volume & Parallel Audio Extraction (`AudioExtractorPort`) | **DONE** | `./gradlew :core:domain:jvmTest :core:database:testDebugUnitTest :core:media-engine:testDebugUnitTest :feature:projects:testDebugUnitTest :feature:editor:testDebugUnitTest :composeApp:assembleDebug :preview-catalog:assembleDebug :composeApp:compileKotlinIosSimulatorArm64` | `0` |
| **Phase 9** | Desktop & Web Expansion — `jvm("desktop")` + `wasmJs` across all 8 modules, Room KMP OS app-data DB (`desktopMain`), IndexedDB + OPFS (`wasmJsMain`), JavaCV/FFmpeg LGPL Desktop engine + native `MenuBar`/DnD/`.icns`/`.ico`, WebGL2 + WebCodecs + local ISO-BMFF `VakEditMp4Muxer` + PWA (`manifest.json`/`sw.js`/COOP+COEP), `VakEditWindowSizeClass` 3-pane NLE & shortcuts | **DONE** | `./gradlew :core:domain:allTests :core:database:desktopTest :core:database:testDebugUnitTest :core:database:wasmJsBrowserTest :core:media-engine:desktopTest :core:media-engine:wasmJsBrowserTest :core:media-engine:testDebugUnitTest :feature:projects:desktopTest :feature:projects:wasmJsBrowserTest :feature:projects:testDebugUnitTest :feature:editor:desktopTest :feature:editor:wasmJsBrowserTest :feature:editor:testDebugUnitTest :composeApp:desktopTest :composeApp:assembleDebug :composeApp:compileKotlinIosSimulatorArm64 :preview-catalog:compileKotlinDesktop :preview-catalog:compileKotlinWasmJs :composeApp:wasmJsBrowserProductionWebpack :composeApp:createDistributable :composeApp:wasmJsBrowserDistribution` | `0` |
| **Phase 8 (Backend)** | `/phase-8-spring-backend` — Kotlin Spring Boot `:server` (Google/LinkedIn OAuth2, JWT, Flyway PostgreSQL schema, User Profile & JSON Project CRUD with optimistic locking, RFC 7807 `ProblemDetail`, Swagger UI, Actuator) | **DONE** | `./gradlew :server:test :server:bootJar` (17/17 tests passed: 14 unit + 3 MockMvc integration) | `0` |
| **Phase 10 (Server Infra & CI/CD)** | Server-Only Docker Isolation, Reverse-Proxy Hardening (`X-Forwarded-Prefix`, CORS, JSONB validation, probes), Unified Nginx Config (`/vakedit-dev/`, `/vakedit-staging/`, `/vakedit/`), 3-Environment GitFlow CI/CD (`development` → `staging` → `main`), & Docs | **DONE** | `./gradlew -PserverOnly=true :server:test :server:bootJar` (`18/18` passed), live PostgreSQL 16 + Flyway integration (`3/3` passed), `nginx -t`, `docker compose config -q`, and 3-env live deployment smoke tests | `0` |
| **Phase 11 (Whisper, Sync & 3-Flavor Android)** | `:server` Flyway `V2__whisper_captions_and_styles.sql`, `WhisperStudioClient`, `CaptionTimelineMapper` (`trackLane = 0, 1, 2`), `/api/v1/text-styles` & `/api/v1/transcriptions/audio`, KMP `:core:network` (Ktor 3 + `SessionTokenStore`), `:core:database` v2 (`MIGRATION_1_2`, `SavedTextStyleEntity`), OAuth2 + Sync + Auto Caption UI, 3-flavor Android (`development`, `staging`, `production`), & `android-ci.yml` | **DONE** | `:server:test` (`25/25`), PostgreSQL 16 Flyway V1+V2 (`4/4`), `nginx -t`, `docker compose config -q`, KMP/Android tests (`:core:domain` `25/25`, `:core:database` `5/5` desktop + `4/4` android, `:core:network` `1/1` desktop + `1/1` android, `:core:media-engine` `3/3` desktop + `2/2` android, `:feature:projects` `3/3` desktop + `3/3` android, `:feature:editor` `6/6` desktop + `6/6` android, `:composeApp` `1/1` desktop), 6 flavor APKs (`development`, `staging`, `production` debug & release), and 3-env live smoke tests | `0` |
| **Phase 12 (Android Advanced Preview Engine)** | Common timeline scheduler, Android MediaCodec decoder sessions, EGL/OpenGL ES preview composition, GPU effects/LUT/chroma/masks, text/sticker overlays, PCM audio mixer, audio EQ/echo/reverb/ducking, `VideoPlayerPort` adapter and feature-flagged Koin integration | **IN PROGRESS — CI validation pending** | `development-pipeline` KMP/Android build and tests; Android instrumentation on emulator/device; surface lifecycle, playback, audio sync, and performance matrix | `PENDING` |

---

## 2. Phase Checklist Breakdown

### Phase 1: Deep Project Understanding & Blueprint Generation
- [x] Inspect official VakEdit Figma design (`xzoaHTpDzLT5dDw0DNHg9B`, pages `02 · Component Library` `2:2` and `03 · VakEdit App Flow & Prototype` `2:3`) via Figma MCP (`get_metadata`, `get_variable_defs`, `get_design_context`, `get_screenshot`).
- [x] Extract exact color palette hex codes, typography scale, corner radii, spacing tokens, and screen-by-screen component inventory.
- [x] Author `ARCHITECTURE_CONTRACT.md` with module dependency DAG, strict module boundaries, exact Kotlin `Port` signatures, Figma design tokens, and `composeResources` offline asset layout.
- [x] Author `PROJECT_STATE.md` with phase gates and Architectural Decision Records (ADRs).

### Phase 2: Gradle Scaffolding, Domain Engine & Undo/Redo Core (`/phase-2-domain`)
- [x] Configure `gradle/libs.versions.toml`, `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, Gradle 8.11.1 wrapper, and build scaffolds for all 8 modules (`:core:domain`, `:core:designsystem`, `:core:database`, `:core:media-engine`, `:feature:projects`, `:feature:editor`, `:preview-catalog`, `:composeApp`).
- [x] Implement `:core:domain` immutable `@Serializable` models (`VideoProject`, `VideoClip`, `SpeedPoint`, `SpeedPreset`, `TextLayer`, `TextAlignment`, `TextStylePreset`, `AudioClip`, `AudioCategory`, `AspectRatio`, `CropMode`, `LutFilter`, `EditorTool`, `TextSubTab`).
- [x] Implement `:core:domain` Port & Repository contracts (`VideoPlayerPort`, `VideoExporterPort`, `FrameExtractorPort`, `MediaPickerPort`, `ProjectRepository`).
- [x] Implement `ProjectHistoryStore` (`StateFlow<EditorSnapshot>`, bounded `ArrayDeque(30)` undo/redo stack, transient `preview()` / `discardPreview()` vs `commit()`).
- [x] Implement UseCases (`SplitVideoClipUseCase`, `TrimVideoClipUseCase`, `EvaluateSpeedCurveUseCase`, `UpdateTextLayerUseCase`, `ReorderClipsUseCase`).
- [x] Write and pass 18 unit tests in `:core:domain/src/commonTest` on `jvmTest` and compile `iosArm64` / `iosSimulatorArm64` / `iosX64` `.klib` targets.

#### Exposed `:core:domain` APIs (Phase 2)
- `com.vakedit.core.domain.model.*`: `VideoProject`, `VideoClip`, `SpeedPoint`, `SpeedPreset`, `TextLayer`, `TextAlignment`, `TextStylePreset`, `AudioClip`, `AudioCategory`, `AspectRatio`, `CropMode`, `LutFilter`, `EditorTool`, `TextSubTab`.
- `com.vakedit.core.domain.port.*`: `VideoPlayerPort`, `PlaybackState`, `VideoExporterPort`, `ExportConfig`, `ExportResolution`, `ExportFps`, `ExportProgress`, `FrameExtractorPort`, `ExtractedFrame`, `MediaPickerPort`, `LocalMediaAlbum`, `LocalMediaItem`, `MediaType`.
- `com.vakedit.core.domain.repository.ProjectRepository`
- `com.vakedit.core.domain.history`: `ProjectHistoryStore`, `EditorSnapshot`
- `com.vakedit.core.domain.usecase`: `EvaluateSpeedCurveUseCase`, `SplitVideoClipUseCase`, `TrimVideoClipUseCase`, `UpdateTextLayerUseCase`, `CenterSnapResult`, `ReorderClipsUseCase`

### Phase 3: Atomic Design System & Isolated Preview Catalog (`/phase-3-designsystem`)
- [x] Wire `composeResources/font/` OFL fonts (`Inter`, `Medula One`, `Bebas Neue`, `Oswald`, `Poppins`, `Playfair Display`, `Lobster`, `Raleway`).
- [x] Implement `VakEditColors`, `VakEditTypography`, `VakEditShapes`, `VakEditSpacing`, and `VakEditTheme` matching extracted Figma tokens pixel-for-pixel.
- [x] Build atomic components (`VakEditPillButton`, `VakEditPrimaryCta`, `VakEditLabeledSlider`, `VakEditSubPanelHeader`, `VakEditSegmentedControl`, `VakEditToolItem`, `VakEditBottomToolBar`, `VakEditConfirmDialog`, `VakEditSafeAreaOverlay`).
- [x] Implement `:preview-catalog` with `FakeVideoPlayerPort`, `FakeFrameExtractorPort`, `FakeMediaPickerPort`, `VideoProjectFixtures`, `@Preview` files (`DesignSystemPreview.kt`, `DialogsAndSlidersPreview.kt`), and `PreviewCatalogScreen`.
- [x] Pass `./gradlew :core:designsystem:assembleDebug :preview-catalog:assembleDebug` and `compileKotlinIosSimulatorArm64` with exit code `0` and zero warnings.

#### Exposed `:core:designsystem` & `:preview-catalog` APIs (Phase 3)
- `com.vakedit.core.designsystem.theme`: `VakEditTheme`, `VakEditColors`, `VakEditColorScheme`, `VakEditShapes`, `VakEditSpacing`, `VakEditTypographySet`, `VakEditOverlayFonts`, `OverlayFontOption`, `rememberVakEditTypography`, `rememberOverlayFontFamily`.
- `com.vakedit.core.designsystem.component`: `VakEditPillButton`, `VakEditPrimaryCta`, `VakEditPillVariant`, `VakEditPillSize`, `VakEditLabeledSlider`, `VakEditSubPanelHeader`, `VakEditSegmentedControl`, `VakEditToolItem`, `VakEditBottomToolBar`, `VakEditConfirmDialog`, `vakeditModalBlurBackdrop`, `VakEditSafeAreaOverlay`, `SafeAreaPlatform`.
- `com.vakedit.core.designsystem.resources`: `VakEditBundledResources`.
- `com.vakedit.core.designsystem.util`: `ByteArray.toImageBitmapOrNull`.
- `com.vakedit.previewcatalog`: `PreviewCatalogScreen`, `fake.FakeVideoPlayerPort`, `fake.FakeFrameExtractorPort`, `fake.FakeMediaPickerPort`, `fixture.VideoProjectFixtures`.

### Phase 4: Interactive Timeline, Speed Curve & Text Gesture Canvases (`/phase-4-canvases`)
- [x] Build `TimelineCanvas.kt` (center playhead, pinch-to-zoom `pixelsPerMs`, filmstrip clips, trim handles with haptic ticks, `T` text track, audio waveform track).
- [x] Build `SpeedCurveCanvas.kt` (`1/8x`–`8x` / `0.25x`–`4x` grid, cubic spline `#7A78FF → #DC4CBD`, draggable nodes, `+ Add`, `Delete`, `Preset` chips).
- [x] Build `TextOverlayCanvas.kt` (pinch-to-scale, rotate, drag, `8.dp` purple center snapping guides, white bounding box + floating Trash/Duplicate pill).
- [x] Register isolated previews (`TimelinePreview.kt`, `SpeedCurvePreview.kt`, `TextOverlayPreview.kt`) in `:preview-catalog`.
- [x] Pass `./gradlew :feature:editor:assembleDebug :preview-catalog:assembleDebug`.

#### Exposed `:feature:editor` & `:preview-catalog` APIs (Phase 4)
- `com.vakedit.feature.editor.canvas`: `TimelineCanvas`, `TimelineDefaults`, `SpeedCurveCanvas`, `SpeedCurveEditorPanel`, `TextOverlayCanvas`
- `com.vakedit.feature.editor.util`: `ByteArray.toImageBitmapOrNull`
- `com.vakedit.previewcatalog.preview`: `InteractiveTimelineShowcase`, `TimelineCanvasPreview`, `InteractiveSpeedCurveShowcase`, `SpeedCurveCanvasPreview`, `SpeedCurveHeroPresetPreview`, `InteractiveTextOverlayShowcase`, `TextOverlayCanvasPreview`

### Phase 5: Hardware Video Engine & Room KMP Persistence (`/phase-5-engine`)
- [x] Implement `:core:database` Room KMP (`VakEditDatabase`, `ProjectEntity`, `ProjectDao`, `ProjectMapper`, `ProjectRepositoryImpl`, `FirstLaunchSeeder` for offline *LIGHTHOUSE* demo, `databaseModule`).
- [x] Implement `:core:media-engine/androidMain` (`AndroidVideoPlayer`, `AndroidFrameExtractor`, `AndroidVideoExporter`, `AndroidTextOverlayRenderer`, `AndroidLutEffectFactory`, `AndroidMediaPicker`, `VideoPlayerSurface`, `OfflineAssetResolver`).
- [x] Implement `:core:media-engine/iosMain` (`IosVideoPlayer`, `IosFrameExtractor`, `IosVideoExporter`, `IosCubeLutBuilder`, `IosMediaPicker`, `VideoPlayerSurface`, `OfflineAssetResolver`).
- [x] Implement shared `CubeLutParser` (`commonMain`) + unit tests in `:core:database` (2/2) and `:core:media-engine` (2/2).
- [x] Bundle 12 CC0 offline assets in `:core:designsystem/src/commonMain/composeResources/files/` (`5 .cube` LUTs, `3 .mp3` music tracks, `3 .wav` SFX, `lighthouse_sample.mp4`).

#### Exposed `:core:database` & `:core:media-engine` APIs (Phase 5)
- `com.vakedit.core.database.di`: `databaseModule`, `platformDatabaseModule`.
- `com.vakedit.core.database.seed`: `FirstLaunchSeeder`.
- `com.vakedit.core.mediaengine.di`: `mediaEngineModule`, `platformMediaEngineModule`.
- `com.vakedit.core.mediaengine.asset`: `BundledAssetDelegate`, `OfflineAssetResolver`.
- `com.vakedit.core.mediaengine.player`: `VideoPlayerSurface`.

### Phase 6: Full Screen Assembly, Koin DI & Final Audit (`/phase-6-assembly`)
- [x] Assemble `:feature:projects` (`ProjectsViewModel`, `MediaPickerViewModel`, `ProjectsDashboardScreen`, `MediaPickerScreen`, `rememberMediaPermissionRequester`, 2/2 unit tests).
- [x] Assemble `:feature:editor` (`EditorViewModel`, `EditorScreen`, `CanvasPanel`, `CanvasCropOverlay`, `FilterPanel`, `SpeedPanel`, `TextPanel`, `AudioPanel`, `BundledAudioCatalog`, `ExportSheet`, exit `VakEditConfirmDialog`, 2/2 unit tests).
- [x] Wire `:composeApp` Koin DI (`domainModule`, `bundledAssetsModule`, `databaseModule`, `mediaEngineModule`, `projectsModule`, `editorModule`), type-safe Navigation Compose (`ProjectsDashboardRoute`, `MediaPickerRoute`, `EditorRoute`, `PreviewCatalogRoute`), `VakEditApplication`, `MainActivity`, `MainViewController`, and `iosApp` SwiftUI shell + `Info.plist`.
- [x] Senior Security & Lifecycle Audit:
  - Verified zero `INTERNET` and stripped transitive `ACCESS_NETWORK_STATE` in merged `AndroidManifest.xml` (debug & release) and zero network/ATS keys in `iosApp/iosApp/Info.plist`.
  - Verified lifecycle cleanup (`DisposableEffect` pause on exit, `EditorViewModel.onCleared` cancelling auto-save/export jobs and calling `videoExporter.cancelExport()` + `videoPlayer.release()`, `PlayerView.onRelease = { it.player = null }`).
  - Verified `./gradlew check assembleDebug :composeApp:compileKotlinIosSimulatorArm64` exits `0` (excluding `iosSimulatorArm64Test`/`linkDebugTestIosSimulatorArm64`/`iosX64Test`/`linkDebugTestIosX64` because `xcrun` lacks `iphonesimulator` SDK on this host).

#### Exposed `:feature:projects`, `:feature:editor`, & `:composeApp` APIs (Phase 6)
- `com.vakedit.feature.projects`: `ProjectsDashboardScreen`, `ProjectsViewModel`, `MediaPickerScreen`, `MediaPickerViewModel`.
- `com.vakedit.feature.editor`: `EditorScreen`, `EditorViewModel`.
- `com.vakedit.feature.editor.panel`: `CanvasPanel`, `CanvasCropOverlay`, `FilterPanel`, `SpeedPanel`, `TextPanel`, `AudioPanel`, `ExportSheet`.
- `com.vakedit.app.di`: `vakeditModules`, `initVakEditKoin`.
- `com.vakedit.app.navigation`: `VakEditApp`, `ProjectsDashboardRoute`, `MediaPickerRoute`, `EditorRoute`, `PreviewCatalogRoute`.
- `com.vakedit.app`: `VakEditApplication`, `MainActivity`, `MainViewController`.

### Phase 9: Desktop (macOS/Windows) & Web (`wasmJs`) Expansion
- [x] Updated `ARCHITECTURE_CONTRACT.md`, `gradle/libs.versions.toml`, and all 8 `build.gradle.kts` modules with `jvm("desktop")` and `wasmJs { browser { ... } }` targets, `compose.desktop.application` packaging (`.dmg` with `vakedit.icns`, `.msi` with `vakedit.ico`), and webpack COOP/COEP headers (`composeApp/webpack.config.d/coop-coep.js`).
- [x] Split `:core:database` into `roomMain` (`androidMain`, `desktopMain`, `iosMain`) and `wasmJsMain`: Desktop `DatabaseFactory` uses OS-standard app-data dirs (`~/Library/Application Support/VakEdit`, `%APPDATA%/VakEdit`); Web `WebProjectRepository` uses IndexedDB (`vakedit_projects_db`) + `OpfsMediaStore` (`opfs://`).
- [x] Added `VakEditWindowSizeClass` (`Compact`, `Medium`, `Expanded`), `VakEditSplitDivider`, `VakEditContextMenu`, `VakEditCommandBus`, resize pointer icons, and hover/secondary-click modifiers in `:core:designsystem`, plus `WidescreenEditorPreview` & `DesktopShortcutsPreview` in `:preview-catalog`.
- [x] Implemented Desktop hardware media engine (`desktopMain`) via JavaCV + LGPL FFmpeg (`DesktopVideoPlayer` with VideoToolbox/D3D11VA + CPU fallback + `javax.sound.sampled` mixer, `DesktopLutProcessor`, `DesktopFrameExtractor`, `DesktopVideoExporter` via Skia + `FFmpegFrameRecorder`, `DesktopAudioExtractor`, `DesktopMediaPicker`, `DesktopLocalMediaImporter`) and `composeApp/src/desktopMain/kotlin/com/vakedit/app/Main.kt` (native `MenuBar` + OS Drag-and-Drop).
- [x] Implemented Web local media engine (`wasmJsMain`): `WebVideoPlayer` (HTML5 `<video>`/`<audio>` + `WebGl2LutRenderer` 3D texture LUT shader + `playbackRate` speed modulation), `WebFrameExtractor`, `WebVideoExporter` (WebCodecs `VideoEncoder` + local pure-JS `VakEditMp4Muxer` + `MediaRecorder` fallback), `WebAudioExtractor` (Web Audio `decodeAudioData` -> OPFS `.wav`), `WebMediaPicker`, `WebLocalMediaImporter`, plus PWA `manifest.json` & offline `sw.js`.
- [x] Upgraded `ProjectsDashboardScreen`, `MediaPickerScreen`, `TimelineCanvas`, and `EditorScreen` (`WidescreenEditorWorkspace`) for adaptive 3-pane NLE layout, horizontal timeline scrollbar, right-click context menus, and global `onPreviewKeyEvent` shortcuts.

### Phase 8 (Backend): Kotlin Spring Boot Backend (`:server`) (`/phase-8-spring-backend`)
- [x] Registered `:server` in `settings.gradle.kts`, configured Spring Boot `3.4.3`, Kotlin `2.2.10`, Flyway `10.20.1`, PostgreSQL, H2 (test), and SpringDoc OpenAPI `2.8.5` in `gradle/libs.versions.toml` and `server/build.gradle.kts`.
- [x] Added `server/docker-compose.yml` (PostgreSQL 16) and `server/src/main/resources/application.yml` with env-var placeholders (`GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `LINKEDIN_CLIENT_ID`, `LINKEDIN_CLIENT_SECRET`, `JWT_SECRET`, `DB_URL`, `DB_USER`, `DB_PASSWORD`).
- [x] Created Flyway migration `server/src/main/resources/db/migration/V1__init.sql` (`users`, `user_auth_providers`, `refresh_tokens`, `projects`, `project_assets` with `LOCAL` storage provider and nullable unused S3 columns).
- [x] Implemented stateless JWT Bearer security (`SecurityConfig`, `JwtTokenProvider`), Google/LinkedIn OAuth2 verification & token rotation (`HttpOAuth2TokenVerifier`, `OAuth2AuthService`, `AuthController`), User Profile endpoints (`/api/v1/users/me`), Project CRUD with ownership, `updatedAfter` delta sync, optimistic locking `409 Conflict`, and soft delete (`/api/v1/projects`), RFC 7807 `ProblemDetail` (`GlobalExceptionHandler`), and OpenAPI config (`OpenApiConfig`).
- [x] Verified with 14 service unit tests (`ProjectServiceTest`, `UserProfileServiceTest`, `OAuth2AuthServiceTest`) and 3 end-to-end MockMvc integration tests (`VakEditApiIntegrationTest`); `./gradlew :server:test :server:bootJar` exited `0`.

#### Exposed `:server` APIs (Phase 8 Backend)
- `com.vakedit.server.controller`: `AuthController` (`/api/v1/auth/oauth/{provider}`, `/api/v1/auth/refresh`, `/api/v1/auth/logout`), `UserProfileController` (`/api/v1/users/me`), `ProjectController` (`/api/v1/projects`, `/api/v1/projects/{id}`), `ServiceInfoController` (`/`).
- `com.vakedit.server.service`: `OAuth2AuthService`, `UserProfileService`, `ProjectService`.
- `com.vakedit.server.security`: `SecurityConfig`, `JwtTokenProvider`, `OAuth2TokenVerifier`, `HttpOAuth2TokenVerifier`.
- `com.vakedit.server.exception`: `GlobalExceptionHandler` (RFC 7807 `ProblemDetail`).

### Phase 10: Server-Only Deployment, Nginx & 3-Environment CI/CD (`development` → `staging` → `main`)
- [x] Isolated `:server` Gradle builds via `settings.gradle.kts` (`-PserverOnly=true`), `settings.server.gradle.kts`, `infrastructure/docker/build.server.gradle.kts`, `.dockerignore`, `infrastructure/docker/server.Dockerfile`, and `infrastructure/docker/docker-compose.server.yml`.
- [x] Hardened `:server` for Nginx subpath reverse proxy & production (`server.forward-headers-strategy: framework`, graceful shutdown, readiness/liveness probes, `ServiceInfoController`, `CORS_ORIGINS`, `projectJson` JSON object validation, RFC 7807 handlers, `application-postgres-test.yml`).
- [x] Added unified Nginx configuration (`infrastructure/nginx/shashankbisht.com.nginx.conf` + `infrastructure/nginx/vakedit.locations.conf`) routing `/vakedit-dev/` (`127.0.0.1:8301`), `/vakedit-staging/` (`127.0.0.1:8302`), and `/vakedit/` (`127.0.0.1:8303`) while preserving existing host services.
- [x] Added deployment & operational scripts (`scripts/deploy-server.sh`, `scripts/apply-nginx.sh`, `scripts/smoke-test-server.sh`) and `.env.server.example`.
- [x] Configured GitHub Actions 3-environment GitFlow CI/CD (`.github/workflows/server-ci.yml` + `.github/workflows/server-cd.yml`) for `development` → `staging` → `main`.
- [x] Updated project documentation (`README.md`, `ARCHITECTURE_CONTRACT.md`, `PROJECT_STATE.md`, `docs/SERVER_DEPLOYMENT_AND_CICD.md`, `docs/SERVER_API_GUIDE.md`).

### Phase 11: Whisper Studio Integration, Cloud Sync, Custom Text Styles & 3-Flavor Android App
- [x] `:server`: Added Flyway `V2__whisper_captions_and_styles.sql` (`user_text_styles`, `transcription_jobs`), `WhisperStudioClient` (`X-API-Key` + JWT login fallback, `/files/upload`, `/transcriptions`, `/transcriptions/{job_id}`, paginated `/segments/by-result/{result_id}`), `CaptionTimelineMapper` (`trackLane = 0` sentences, `trackLane = 1` words, `trackLane = 2` top header), `TextStyleController` (`/api/v1/text-styles`), `TranscriptionController` (`/api/v1/transcriptions/audio` `202 Accepted`), `100MB` multipart limit, `128M` Nginx limit, and `extra_hosts: ["host.docker.internal:host-gateway"]`.
- [x] Android 3-Environment Flavors (`composeApp/build.gradle.kts`, `AndroidManifest.xml`): Configured `INTERNET` + `ACCESS_NETWORK_STATE`, `buildFeatures.buildConfig = true`, and `productFlavors` (`development` -> `com.vakedit.app.dev` / `vakedit-dev`, `staging` -> `com.vakedit.app.staging` / `vakedit-staging`, `production` -> `com.vakedit.app` / `vakedit`; `production` maps to `main` branch since AGP 9 reserves `main` as a source set name).
- [x] `:core:network` & `:core:database` v2: Added Ktor 3 multiplatform HTTP client (`OkHttp`, `Darwin`, `Js`, `MockEngine`), `SessionTokenStore` with automatic JWT refresh on `401`, `VakEditCloudService` (`CloudAuthPort`, `CloudSyncPort`, `AutoCaptionPort`), `TextStyleRepository`, and `VakEditDatabase` v2 with `MIGRATION_1_2` (`SavedTextStyleEntity` + `ProjectEntity` sync metadata) + `WebTextStyleRepository` (`wasmJsMain`).
- [x] `:feature:projects` & `:feature:editor`: Added Google/LinkedIn OAuth2 login, profile editor, and `Sync Now` (`ProjectsDashboardScreen` & `ProjectsViewModel`) while preserving offline editing; added `Save Style`, saved style chips, and `Auto Caption (AI)` multi-layer caption generation (`TextPanel` & `EditorViewModel`).
- [x] CI/CD & Verification: Added `.github/workflows/android-ci.yml`, verified all server & KMP/Android tests (`0` failed/skipped), verified all 6 flavor APKs (`development`, `staging`, `production` debug & release), and deployed + smoke-tested all 3 server environments.

---

## 3. Architectural Decision Records (ADRs)

### ADR-001: Adaptation of Figma Template Auth, Paywall, and Cloud Tab to 100% Offline Scope
- **Context:** The Figma community template includes Frame 1 (`Login` / `Sign in`), Frame 2 (`Go pro` `$25,99/year` / `$11,99/week` paywall), and Frame 3's `Recents | Cloud` tab.
- **Decision:** Per `vakedit-architect.md` and `phase-1-blueprint.md`, VakEdit is strictly 100% offline-first with zero network access, zero `INTERNET` permissions, and 100% free bundled assets. Therefore:
  1. The app launches directly into `ProjectsDashboardScreen` (Frame 4) without Login/Sign-in gates or Pro paywall screens.
  2. Frame 3's `Recents | Cloud` segmented pill maps directly to `Recents | Albums` querying local device storage offline via `MediaPickerPort`.
  3. Frame 4's context menu `Share` item maps to offline project `Duplicate` (while exported `.mp4` files are saved locally to gallery via `Movies/VakEdit` / `PHPhotoLibrary`).
- **Consequences:** All visual tokens (glow borders, pill radii, typography, dark surfaces) from Frames 1–2 are preserved in `:core:designsystem`, while zero network or IAP code enters the codebase.

### ADR-002: Canonical Figma Color Palette Overrides Placeholder Brief Colors
- **Context:** `phase-3-designsystem.md` listed illustrative hex values (`#0D0D0F`, `#1A1A1F`, `#26262E`, `#6C63FF`, `#FF4D6A`). Direct inspection of the official VakEdit Figma file (`xzoaHTpDzLT5dDw0DNHg9B`) confirmed the production colors: `#000000` background, `#1C1C1E`/`#272729`/`#25242C` elevated surfaces, `#343437` borders, `#7A78FF` primary purple, `#E478FF`/`#DC4CBD` gradient accents, and `#FF0000`/`#FFE5E5` destructive accents.
- **Decision:** `VakEditColors.kt` in Phase 3 will use the exact hex codes extracted from Figma (`#000000`, `#7A78FF`, `#272729`, `#1C1C1E`, `#E478FF`, `#DC4CBD`, `#FF0000`, `#FFE5E5`, `#FFFFFF`).
- **Consequences:** Pixel-accurate fidelity against all 15 Figma frames.

### ADR-003: Substitution of Proprietary Font (`Helvetica Neue`) with Bundled OFL Font
- **Context:** Figma Frame 14 (`Text` font wheel) displays `Helvetica Neue` alongside Google Fonts (`Bebas Neue`, `Oswald`, `Lobster`, `Poppins`, `Playfair`, `Raleway`). `Helvetica Neue` is proprietary and cannot be redistributed in `composeResources/font/`.
- **Decision:** Bundle 100% free OFL fonts only (`Inter` for UI & neo-grotesque text option, plus `Medula One`, `Bebas Neue`, `Oswald`, `Poppins`, `Playfair Display`, `Lobster`, `Raleway`).
- **Consequences:** Full legal compliance with the 100% free offline assets mandate on both Android and iOS.

### ADR-004: Speed Curve Range Alignment (`1/8x`–`8x` Visual Scale with `0.25x`–`4.0x` Safe Clamping Option)
- **Context:** Figma Frames 12 & 13 depict `1/8x` (`0.125x`) through `8x` labels, while Phase 2 & 4 specs mention `0.25x`–`4.0x` presets.
- **Decision:** `EvaluateSpeedCurveUseCase` in `:core:domain` will support the full `0.125f..8.0f` (`1/8x`–`8x`) domain range with `0.25f..4.0f` standard quick presets and `Montage` / `Hero` / `Bullet` curve presets, rendering `1/8x`–`8x` bounds in `SpeedCurveCanvas` to match Figma Frame 12 & 13 cleanly while keeping audio pitch/export stable.
- **Consequences:** Both the Figma visual ticks (`1/8x, 1/4x, 1/2x, 1x, 2x, 4x, 8x`) and Phase 2/4 math specs work seamlessly without schema changes.


### Phase 12: Android-First Advanced Preview Engine (`ChatGpt-CodeChanges`)

- [x] Create the `ChatGpt-CodeChanges` branch from `development`; keep changes as separate, readable commits.
- [x] Add pure Kotlin `TimelineScheduler` and `TimelineFramePlan` for primary video, overlays, audio, text, and sticker timeline selection/source-time mapping.
- [x] Add Android MediaCodec decoder sessions, SurfaceTexture/OES decoder targets, EGL lifecycle, and a dedicated GL dispatcher.
- [x] Add GPU composition for transforms/keyframes, LUTs, color controls, selected video effects, chroma key, masks, rounded video overlays, text, and static sticker bitmaps.
- [x] Add PCM audio decoding/mixing, speed mapping, fades, volume keyframes, five-band EQ, basic echo/reverb, and signal-threshold voiceover ducking.
- [x] Add `AndroidAdvancedVideoPlayer` adapter and Koin feature flag. The advanced preview remains disabled by default while validation is pending.
- [x] Keep export on the existing Media3 Transformer path during preview-engine development.
- [x] Add common timeline tests and Android preview instrumentation coverage.
- [x] Add `docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md` and link it from the README.
- [x] Complete the multi-layer timeline upgrade (`Text`, `Sticker`, `Overlay`, `Video`, `Audio` tracks always visible with trailing `+` tiles, left `+` badges, `TimelineStickerPill`, and elevated between-clip `[+]` cut transition buttons).
- [x] Implement 36 categorized offline GPU shader transitions (`Base` × 12, `Matte` × 12, `Effect` × 12) + VN-style `TransitionsPanel`, `SplitVideoClipUseCase` cut reset (`NONE`), and true A → B cross-clip preview/export across Android (`AndroidTransitionGlsl` + `AndroidExportTransitionGlEffect`), Desktop (`DesktopTransitionCompositor`), Web (`WebTransitionCompositor`), and iOS (`IosTransitionCompositor`).
- [ ] Run Android instrumentation tests on a supported emulator and physical devices.
- [ ] Measure dropped frames, memory, thermal behavior, decoder limits, and audio/video drift.
- [ ] Implement remaining stabilization, full HSL curve preview, and thermal benchmark hardening documented in `docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md`.
