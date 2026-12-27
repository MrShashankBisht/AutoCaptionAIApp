# VakEdit Offline KMP Video Editor — Architecture Contract

> **Source of Truth:** This document governs all module boundaries, Kotlin Multiplatform `Port` contracts, bundled offline assets, and pixel-accurate Figma design tokens for Phases 2–6.
> **Official Figma Design:** `Video-editor-app--Community-` (`fileKey = yl2nm92sudT1xJxSOIo9Gx`, `node-id = 502:10`, Page `0:1 UI screens`, reference viewport `428 × 928 dp`).

---

## 1. Non-Negotiable Architectural Mandates

1. **Offline-First Core with Optional Cloud Sync & AI Captions (Phase 11):**
   - Local video editing, playback, LUTs, speed curves, and hardware export work 100% offline even when signed out, with all bundled fonts (OFL), icons (Lucide Apache 2.0), `.cube` 3D LUTs (CC0), and audio/SFX tracks (CC0) packaged locally in `composeResources`.
   - `composeApp/src/androidMain/AndroidManifest.xml` enables `INTERNET` and `ACCESS_NETWORK_STATE` for optional VakEdit Cloud Sync, Google/LinkedIn OAuth2 login, custom text style sync, and Whisper Studio AI Auto Captions via `:core:network` (Ktor 3).
   - Android builds define 3 environment `productFlavors` (`development` -> `com.vakedit.app.dev`, `staging` -> `com.vakedit.app.staging`, `production` -> `com.vakedit.app`; `production` maps to the `main` branch because AGP 9 reserves `main` as a source set name).
2. **SOLID & KISS Architecture:**
   - **SRP:** UI composables render state and emit intents; state holders/use-cases compute timeline math; hardware/local engines (`Media3` / `AVFoundation` / `JavaCV FFmpeg` / `WebCodecs + WebGL2`) only execute playback, frame extraction, and export.
   - **OCP:** Editor tools (`Canvas`, `Filter`, `Speed`, `Text`, `Audio`, `Overlay`, `Keyframe`) plug into a sealed `EditorTool` hierarchy without altering the core timeline engine. Adaptive layouts use `VakEditWindowSizeClass` (`Compact`, `Medium`, `Expanded`) in `:core:designsystem` rather than forking screens per platform.
   - **DIP:** `commonMain` never imports Android (`android.*`, `androidx.media3.*`), iOS (`platform.*`, `AVFoundation.*`, `CoreImage.*`), Desktop (`java.awt.*`, `javax.sound.*`, `org.bytedeco.*`), or Browser (`org.w3c.dom.*`, `kotlinx.browser.*`, Web APIs). All platform capabilities sit behind `:core:domain` `Port` interfaces.
   - **KISS:** One single immutable `@Serializable` `VideoProject` state tree drives the editor, Room KMP (`androidMain`, `desktopMain`, `iosMain`) / IndexedDB+OPFS (`wasmJsMain`) persistence, and the bounded `ArrayDeque(30)` Undo/Redo stack (`ProjectHistoryStore`).
3. **Isolated Preview Catalog:**
   - Every atomic component, dialog, slider, timeline track, speed curve, and text gesture overlay MUST have standalone `@Preview` functions inside `:preview-catalog` backed by fake ports—never mixed into production feature screens or `:composeApp` release/debug hot paths.

---

## 2. Gradle Multi-Module Dependency Graph

### 2.1 Target Toolchain & Versions (`gradle/libs.versions.toml`)
- **Kotlin:** `2.2.x` (KMP targeting `androidTarget`, `iosX64` / `iosArm64` / `iosSimulatorArm64`, `jvm("desktop")`, and `wasmJs { browser { ... } }`)
- **Compose Multiplatform:** `1.7.x` (`composeResources`, `compose.desktop`, `wasmJs` Skiko canvas, Material3 base primitives wrapped by `:core:designsystem`)
- **DI:** Koin `4.x` (`koin-core`, `koin-compose`, `koin-compose-viewmodel`)
- **Database:** Room KMP (`androidx.room:room-runtime`, `androidx.sqlite:sqlite-bundled`) in `roomMain` (`androidMain`, `desktopMain`, `iosMain`); IndexedDB + OPFS (`WebProjectRepository`) in `wasmJsMain`
- **Serialization & Async:** `kotlinx-serialization-json`, `kotlinx-coroutines-core`, `kotlinx-datetime`, `kotlinx-browser` (`wasmJsMain`)
- **Icons:** Lucide Compose Icons (Apache 2.0)
- **Android Engine:** Jetpack Media3 (`media3-exoplayer`, `media3-transformer`, `media3-effect`, `media3-common`)
- **iOS Engine:** Native `AVFoundation`, `CoreImage` (`CIFilter.colorCubeWithColorSpace`), `Photos` (`PHPhotoLibrary` / `PHAsset`)
- **Desktop Engine (`desktopMain`):** JavaCV + FFmpeg LGPL (`org.bytedeco:javacv`, `org.bytedeco:ffmpeg-platform`), VideoToolbox / DXVA2 / D3D11 hardware decode with CPU fallback, `javax.sound.sampled` audio mixer, `AWT FileDialog` & Drag-and-Drop
- **Web Engine (`wasmJsMain`):** HTML5 `<video>`, Web Audio API, WebGL2 3D LUT shader pipeline, WebCodecs (`VideoEncoder`/`AudioEncoder`) + local JS ISO-BMFF `mp4-muxer`, OPFS (`Origin Private File System`), PWA `manifest.json` + offline Service Worker (`sw.js`)

### 2.2 Module Dependency DAG

```
                      ┌──────────────┐
                      │ :composeApp  │  (App Entry, Koin Root, Type-Safe Navigation)
                      └──────┬───────┘
          ┌──────────────────┼──────────────────┬──────────────────┐
          ▼                  ▼                  ▼                  ▼
  ┌───────────────┐  ┌───────────────┐  ┌──────────────┐  ┌─────────────────┐
  │:feature:editor│  │:feature:      │  │:core:        │  │:preview-catalog │
  │               │  │ projects      │  │ media-engine │  │ (Debug/Catalog) │
  └───────┬───────┘  └───────┬───────┘  └──────┬───────┘  └────────┬────────┘
          │                  │                 │                   │
          ├──────────┬───────┴─────────┐       │                   │
          ▼          ▼                 ▼       ▼                   ▼
  ┌──────────────┐ ┌───────────────────────────┐         ┌──────────────────┐
  │:core:        │ │       :core:database      │         │:core:designsystem│
  │ designsystem │ └─────────────┬─────────────┘         └────────┬─────────┘
  └──────┬───────┘               │                                │
         │                       ▼                                │
         │               ┌───────────────┐                        │
         └──────────────►│ :core:domain  │◄───────────────────────┘
                         └───────────────┘
```

### 2.3 Strict Dependency Rules

| Module | Allowed Internal Dependencies | Forbidden Dependencies (Enforced) |
| :--- | :--- | :--- |
| `:core:domain` | **None** (Pure Kotlin `commonMain`: stdlib, `coroutines`, `serialization`, `datetime`) | Compose, Material, Android SDK, iOS Foundation/UIKit, AWT/Swing/FFmpeg, Browser DOM/JS, Room, Media3 |
| `:core:designsystem` | `:core:domain` (only if pure UI enums/models are shared; prefer self-contained UI models), Compose Multiplatform, `composeResources`, Lucide Icons | `:core:database`, `:core:media-engine`, `:feature:*`, platform video SDKs |
| `:core:database` | `:core:domain`, Room KMP (`VakEditDatabase` v2 with `MIGRATION_1_2`, `ProjectEntity` sync metadata, `SavedTextStyleEntity`) + SQLite Bundled (`roomMain`), Browser IndexedDB/OPFS + `localStorage` (`wasmJsMain`) | `:core:designsystem`, `:core:media-engine`, `:feature:*` |
| `:core:network` | `:core:domain`, Ktor 3 (`OkHttp` Android/Desktop, `Darwin` iOS, `Js` wasmJs), `SessionTokenStore`, OAuth2/Profile/ProjectSync/TextStyle/AutoCaption clients | `:core:designsystem`, `:core:database`, `:core:media-engine`, `:feature:*` |
| `:core:media-engine` | `:core:domain` (`Media3` on Android, `AVFoundation`/`CoreImage` on iOS, `JavaCV`/`FFmpeg` on Desktop, `WebGL2`/`WebCodecs`/OPFS on WasmJs) | `:core:database`, `:core:designsystem`, `:feature:*` |
| `:feature:projects` | `:core:domain`, `:core:designsystem`, `:core:database` (via repository interfaces) | `:feature:editor`, `:core:media-engine` implementation classes |
| `:feature:editor` | `:core:domain`, `:core:designsystem`, `:core:database` (via repository interfaces) | `:feature:projects`, `:core:media-engine` implementation classes |
| `:preview-catalog` | `:core:domain`, `:core:designsystem`, `:feature:editor`, `:feature:projects` (composables only via fake ports) | `:core:media-engine`, `:core:database` |
| `:composeApp` | All modules (Koin assembly & navigation wiring) | Direct platform video rendering logic outside `:core:media-engine` |

---

## 3. Canonical Port Interfaces & Domain Contracts (`:core:domain`)

All platform and storage capabilities live in `com.vakedit.core.domain.port` and `com.vakedit.core.domain.repository` as pure Kotlin interfaces.

### 3.1 `VideoPlayerPort`

```kotlin
package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.StateFlow

data class PlaybackState(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val isBuffering: Boolean = false,
    val activeClipId: String? = null
)

interface VideoPlayerPort {
    val playbackState: StateFlow<PlaybackState>

    /** Binds or updates the playback timeline from the immutable VideoProject snapshot. */
    suspend fun loadProject(project: VideoProject)

    /** Applies live non-destructive preview updates (LUT intensity, text transforms, volume) without full reload when possible. */
    suspend fun updateLiveParameters(project: VideoProject)

    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun setMuted(muted: Boolean)
    fun release()
}
```

### 3.2 `VideoExporterPort`

```kotlin
package com.vakedit.core.domain.port

import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow

enum class ExportResolution(val label: String, val width: Int, val height: Int) {
    HD_720P("720p", 720, 1280),
    FHD_1080P("1080p", 1080, 1920),
    UHD_4K("4K", 2160, 3840)
}

enum class ExportFps(val value: Int) {
    FPS_24(24),
    FPS_30(30),
    FPS_60(60)
}

data class ExportConfig(
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val fps: ExportFps = ExportFps.FPS_30,
    val outputFileName: String
)

sealed interface ExportProgress {
    data object Idle : ExportProgress
    data class Preparing(val step: String) : ExportProgress
    data class Rendering(val progress: Float) : ExportProgress // 0.0f..1.0f
    data class Completed(val outputUri: String, val durationMs: Long) : ExportProgress
    data class Failed(val reason: String, val cause: Throwable? = null) : ExportProgress
    data object Cancelled : ExportProgress
}

interface VideoExporterPort {
    /**
     * Renders the multi-clip project (trims, speed ramps, .cube 3D LUTs,
     * rasterized text layers, and mixed music/SFX audio) offline to local gallery storage.
     */
    fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress>
    fun cancelExport()
}
```

### 3.3 `FrameExtractorPort`

```kotlin
package com.vakedit.core.domain.port

/**
 * Platform-backed thumbnail frame extractor for timeline filmstrips and project cover cards.
 * Returns encoded PNG/JPEG bytes or platform-decoded image handles keyed by (sourceUri, timestampMs).
 */
data class ExtractedFrame(
    val sourceUri: String,
    val timestampMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val imageBytes: ByteArray
)

interface FrameExtractorPort {
    /** Extracts a single frame near [timestampMs] scaled to [targetWidthPx] x [targetHeightPx]. */
    suspend fun extractFrame(
        sourceUri: String,
        timestampMs: Long,
        targetWidthPx: Int = 120,
        targetHeightPx: Int = 160
    ): Result<ExtractedFrame>

    /** Batch-extracts evenly spaced filmstrip frames for a timeline clip. */
    suspend fun extractFilmstrip(
        sourceUri: String,
        startMs: Long,
        endMs: Long,
        frameCount: Int,
        targetWidthPx: Int = 96,
        targetHeightPx: Int = 128
    ): List<ExtractedFrame>

    fun clearCache()
}
```

### 3.4 `MediaPickerPort`

```kotlin
package com.vakedit.core.domain.port

import kotlinx.coroutines.flow.Flow

enum class MediaType { VIDEO, IMAGE }

data class LocalMediaAlbum(
    val id: String,
    val name: String,
    val itemCount: Int,
    val coverUri: String?
)

data class LocalMediaItem(
    val id: String,
    val uri: String,
    val type: MediaType,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val dateAddedEpochSec: Long,
    val albumId: String,
    val albumName: String
)

interface MediaPickerPort {
    /** Queries local device albums offline via ContentResolver (Android) / PHAssetCollection (iOS). */
    fun observeAlbums(): Flow<List<LocalMediaAlbum>>

    /** Queries local device videos/photos offline, optionally filtered by [albumId] (null = Recents). */
    fun observeMedia(albumId: String? = null): Flow<List<LocalMediaItem>>

    /** Ensures read media permissions are granted before querying local gallery. */
    suspend fun hasMediaPermission(): Boolean
}
```

### 3.5 `ProjectRepository` (`:core:domain/repository`)

```kotlin
package com.vakedit.core.domain.repository

import com.vakedit.core.domain.model.VideoProject
import kotlinx.coroutines.flow.Flow

interface ProjectRepository {
    fun observeAllProjects(): Flow<List<VideoProject>>
    suspend fun getProjectById(id: String): VideoProject?
    suspend fun saveProject(project: VideoProject)
    suspend fun duplicateProject(id: String): VideoProject?
    suspend fun renameProject(id: String, newTitle: String)
    suspend fun deleteProject(id: String)
    suspend fun seedDemoProjectIfEmpty()
}
```

---

## 4. Extracted Figma Design System Contract (`:core:designsystem`)

All tokens below were extracted directly from the official VakEdit Figma file (`yl2nm92sudT1xJxSOIo9Gx`, `node-id = 502:10`, frames `1..15`) and serve as the **pixel-exact specification** for Phase 3 (`:core:designsystem`).

### 4.1 Color Palette (`VakEditColors.kt`)

| Token Name | Hex / ARGB | Opacity | Figma Source & Role |
| :--- | :--- | :--- | :--- |
| `BackgroundPrimary` | `#000000` | 100% | Primary canvas background across all 15 frames (`bg-black`) |
| `BackgroundScrimDark` | `#0B0B0B` | 100% | Project card bottom gradient scrim end (Frame 4 `1:2786`) |
| `BackgroundFadeEdge` | `#121317` | 100% | Dashboard bottom scroll fade overlay (Frame 4 `1:2787`) |
| `SurfaceDarkest` | `#030303` | 100% | Selected plan/option card fill (Frame 2 `1:1805`) |
| `SurfaceElevated` | `#1C1C1E` | 100% | `Crop \| Fit` toggle track, Music/Audio inactive control containers (Frames 8, 11) |
| `SurfaceCard` | `#272729` | 100% | Speed Curve canvas box, Alignment buttons, Color tool buttons, Music player card base (Frames 10, 11, 12, 15) |
| `SurfaceTimelineTrack` | `#25242C` | 100% | Audio waveform track background & inactive text track pill (Frame 6) |
| `SurfaceSegmentedActive` | `#303033` | 100% | Active segment fill (`Recents` / `Music`) (Frames 3 `1:2752`, 11) |
| `SurfaceControlPill` | `#433F4D` | 100% | Subtle raised pill / confirm circle neutral surface (Frame 6) |
| `SurfaceFloatingDock` | `#000000` | 30% | Floating bottom dashboard dock (`backdrop-blur 20.dp`, Frame 4 `1:2823`) |
| `SurfaceLightModal` | `#FFFFFF` | 100% | Confirmation modal card, context menu popover, light CTA pills, floating text action pill (Frames 1, 4, 5, 10, 14) |
| `BorderSubtle` | `#343437` | 100% | Segmented control outer `1.dp` stroke (Frame 3 `1:2751`) |
| `BorderMuted` | `#6A6A6A` | 100% | Unselected card `1.dp` border (Frame 2 `1:1806`) |
| `BorderLightMuted` | `#7A7A7A` | 50% | Modal secondary `Cancel` pill `1.dp` stroke (Frame 5 `1:940`) |
| `BorderWhite` | `#FFFFFF` | 100% | Selected filter/music card `2.dp` border, crop frame & rule-of-thirds grid, outline CTA (Frames 1, 7, 8, 11) |
| `GridLineSubtle` | `#FFFFFF` | 14% | Speed curve dashed horizontal gridlines (Frame 12) |
| `AccentPurple` | `#7A78FF` | 100% | **Primary brand accent:** `Create` CTA, `+` FABs, selection badges, active tool icons & indicator dots, active timeline clip/text borders, active aspect ratio, active font (`Oswald`), curve/slider start (Frames 2–14) |
| `AccentPurpleGlow` | `#7A78FF` | 60% | `24.dp` ambient glow on selected focus cards (Frame 2 `1:1805`) |
| `AccentMagenta` | `#E478FF` | 100% | Active slider track gradient end & slider thumb (Frame 10) |
| `AccentPink` | `#DC4CBD` | 100% | Speed curve trailing gradient end & trailing control node (Frame 12; gradient ramp `#7A78FF → #956CEE → #AC62DF → #C158CF → #DC4CBD`) |
| `SliderTrackInactive` | `#191919` | 100% | Unfilled track portion of labeled sliders (Frame 10) |
| `TextPrimary` | `#FFFFFF` | 100% | Headers, active tab text, timestamps, project titles, primary labels |
| `TextOnLight` | `#000000` | 100% | Text/icons inside `#FFFFFF` modals, pills, and context menus |
| `TextSecondary` | `#7A7A7A` | 100% | Modal body text & `Cancel` label (Frame 5 `1:937`, `1:942`) |
| `TextMuted` | `#6A6A6A` | 100% | Context menu labels (`Edit`, `Duplicate`, `Delete`), secondary descriptions (Frames 2, 4) |
| `TextDisabled` | `#666666` | 100% | Inactive segmented tab text (Frame 3 `1:2754`) |
| `DestructiveRed` | `#FF0000` | 100% | Trash icon inside confirmation modal (Frame 5) |
| `DestructiveTint` | `#FFE5E5` | 100% | `46.dp` circular badge behind destructive trash icon (Frame 5) |
| `BadgeScrim` | `#000000` | 50% | Duration badge pill (`00:50`) on media grid thumbnails (Frame 3 `1:2761`) |
| `StatusIndicatorGreen` | `#34C759` | 100% | `6.dp` status dot beside top-left profile badge (Frame 4 `1:2843`) |
| `TextColorSwatches` | List | 100% | Frame 15 swatch strip: `#FFFFFF`, `#C8C8C8`, `#777777`, `#404040`, `#1E1E1E`, `#FFDF36`, `#FBD301`, `#FB9600`, `#FB4B00`, `#FE0000`, `#F5C6E8` |

> **Design Note vs. Phase 3 Brief:** The official Figma file specifies `#000000` (pure black), `#1C1C1E`/`#272729` (surfaces), `#7A78FF` (primary accent purple), `#E478FF`/`#DC4CBD` (magenta/pink gradient stops), and `#FF0000`/`#FFE5E5` (destructive). Phase 3 MUST implement these exact Figma hex codes in `VakEditColors.kt`.

### 4.2 Typography Scale (`VakEditTypography.kt`)

**Primary UI Typeface:** `Inter` (Light `300`, Regular `400`, Medium `500`, Bold `700`).
**Brand Wordmark Typeface:** `Medula One` (Regular `400`).

| Token Name | Font Family & Weight | Size (`sp`) | Line Height (`sp`) | Figma Reference |
| :--- | :--- | :--- | :--- | :--- |
| `brandSplash` | `Medula One` Regular | `68.56.sp` | `52.56.sp` | Frame 1 `VakEdit` (`1:2891`) |
| `brandHeader` | `Medula One` Regular | `33.91.sp` | `26.sp` | Frame 4 `VakEdit` (`1:2835`) |
| `projectCardTitle` | `Inter` Bold (700) | `30.sp` | `23.sp` | Frame 4 `LIGHTHOUSE` (`1:2795`) |
| `heroTitle` | `Inter` Medium (500) | `24.sp` | `32.sp` | Frame 2 headline (`1:1802`) |
| `heroSubtitle` | `Inter` Medium (500) | `20.sp` | `26.5.sp` | Frame 1 headline (`1:2904`) |
| `dialogTitle` | `Inter` Bold (700) | `18.sp` | `23.sp` | Frame 5 `Are you sure?` (`1:936`) |
| `ctaButton` | `Inter` Medium (500) | `18.sp` | `23.sp` | Frames 1, 2, 3 `Create` (`1:2757`) |
| `screenTitle` | `Inter` Bold (700) | `16.sp` | `23.sp` | Top bar titles `Media`, `Edit`, `Canvas`, `Filter`, `Speed`, `Text`, `Music`, `Align`, `Color`, `Style` |
| `bodyMedium` | `Inter` Medium (500) | `14.sp` | `23.sp` | Frame 4 date `11 Dec 2022` (`1:2796`), Frame 5 buttons (`1:941`) |
| `bodyRegular` | `Inter` Regular (400) | `14.sp` | `23.sp` | Frame 5 modal body (`1:937`) |
| `labelMedium` | `Inter` Medium (500) | `12.sp` | `16.sp` | Tool labels, slider readouts (`15.7`), context menu (`29.5.sp` line height `1:2816`) |
| `labelRegular` | `Inter` Regular (400) | `12.sp` | `16.sp` | Segmented tabs `Recents` / `Albums`, filter names (`Cinematic`), audio subtitle |
| `microBadge` | `Inter` Regular (400) | `10.sp` | `10.sp` | Clip duration pill `00:50` (`1:2762`), card duration `08:15` (`1:2797`), timeline ruler `0s`/`1s`, curve bounds `8x`/`1/8x` |

**Video Text-Layer Font Picker Scale (Frame 14):**
1. *Bebas Neue* (`BEBAS NEUE` — Condensed All-Caps Display)
2. *Oswald* (`Oswald` — Condensed Bold Sans; shown active in `#7A78FF`)
3. *Poppins* / *Inter* (Clean Geometric/Grotesque Sans; replaces proprietary *Helvetica Neue* in Figma Frame 14)
4. *Lobster* (`Lobster` — Bold Brush Script; also powers *Origin* style card)
5. *Playfair Display* (`Playfair` — High-Contrast Serif; also powers *LAST SHOT* template)
6. *Raleway* (`Raleway` — Thin/Light Geometric Sans)
7. *Medula One* (VakEdit Brand Display)

### 4.3 Corner Radii Tokens (`VakEditShapes.kt`)

| Token Name | Value (`dp`) | Figma Usage |
| :--- | :--- | :--- |
| `RadiusXs` | `2.dp` | Tiny icon accents (`1:2837`) |
| `RadiusSm` | `8.dp` | Media grid thumbnails (`1:2730`), Segmented control & active tab (`1:2751`), Context menu popover (`1:2815`), Timeline clips & text pills, Aspect ratio buttons, Alignment/Color tool buttons, Speed preset chips, Text Style cards |
| `RadiusMd` | `12.dp` | Audio track player card (Frame 11), Speed Curve coordinate container (Frame 12), Color swatch bar container (Frame 15) |
| `RadiusLg` | `15.dp` | Dashboard project cards (`1:2783`, `1:2785`), Filter cards, Duration badge pill (`1:2761`) |
| `RadiusDialog` | `18.dp` | Exit confirmation modal card (`1:935`) |
| `RadiusPill` | `30.5.dp` | Primary `Create` CTA (`1:2756`), Modal buttons (`1:939`), Floating text action pill, Selection badge circle (`CircleShape`), Speed `2x` active pill |
| `RadiusDock` | `43.5.dp` | Floating bottom dashboard dock (`1:2823`) |

### 4.4 Spacing & Component Dimension Tokens (`VakEditSpacing.kt`)

- **Base Grid:** `4.dp` (`xs = 4.dp`, `sm = 8.dp`, `md = 12.dp`, `lg = 16.dp`, `xl = 24.dp`, `xxl = 32.dp`)
- **Screen Horizontal Padding:** `31.dp` (Dashboard cards & Media Grid `31.dp`, Modal horizontal inset `38.dp`, Full-width CTA horizontal inset `48.dp`)
- **Grid Gutter:** `8.dp` horizontal & vertical in 3-column Media Picker (`116.7 × 114.dp` aspect ~1:1 tiles)
- **Component Sizing:**
  - `TopBarHeight = 56.dp` (Sub-panel header with `X`, bold `16.sp` centered title, `36.dp` circular `✓` commit button)
  - `PrimaryCtaHeight = 61.dp` (Radius `30.5.dp`)
  - `CompactPillHeight = 35.dp` (Modal buttons width `94.dp`, Segmented control width `208.dp`)
  - `FloatingDockSize = 269.dp × 87.dp` (Center `+` FAB `60.dp`, side action icons `24.dp`)
  - `ModalCardSize = 351.dp × 245.dp` (Warning icon circle `46.dp`)
  - `SelectionBadgeSize = 22.dp` (Top-right offset `6.dp`)
  - `SpeedAddFabSize = 48.dp` (`+` Add point circle)
  - `SliderTrackHeight = 3.dp`, `SliderThumbSize = 14.dp`, `SliderLabelWidth = 44.dp`
  - `TimelineVideoTrackHeight = 56.dp`, `TimelineTextTrackHeight = 32.dp`, `TimelineAudioTrackHeight = 48.dp`, `TimelinePlayheadWidth = 2.dp`
  - `MagneticSnapThreshold = 8.dp` (Purple center alignment guidelines in `TextOverlayCanvas`)

---

## 5. Screen-by-Screen Figma Component Inventory

| Frame | Screen / Modal | Components & Layout Inventory | Target Module |
| :--- | :--- | :--- | :--- |
| **Frame 1** (`1:2863`) | Onboarding / Splash *(Reference)* | Full-bleed video cover, `VakEdit` `Medula One` `68.56.sp`, `61.dp` center play circle, tagline, 4-dot pager, dual `30.5.dp`-radius pills. *(Skipped in offline flow per ADR-001; tokens reused).* | `:core:designsystem` |
| **Frame 2** (`1:1800`) | Go Pro *(Reference)* | Top bar (`X`, `Go pro`), 2-col `#030303` cards (`15.dp` radius, `#7A78FF` border + `24.dp` glow, `21.dp` check badge), `#7A78FF` `61.dp` CTA. *(Omitted per offline/free ADR-001; glow/pill tokens reused).* | `:core:designsystem` |
| **Frame 3** (`1:2728`) | Offline Media Picker (`Media`) | `SubPanelHeader` (`X`, `Media`), `VakEditSegmentedControl` (`Recents` \| `Albums` — adapted from Figma `Cloud`), 3-col thumbnail grid (`8.dp` radius, `8.dp` gap, `00:50` `#000000/50%` duration pill, `22.dp` `#7A78FF` numbered order badge), sticky `#7A78FF` `Create` CTA (`61.dp` height). | `:feature:projects` |
| **Frame 4** (`1:2782`) | Projects Dashboard (`VakEdit`) | Top bar (`40.dp` avatar + `6.dp` green dot, `VakEdit` `33.91.sp`, quick tools), vertical project cards (`15.dp` radius, `42.dp` play icon, `#0B0B0B` gradient scrim, `30.sp` title `LIGHTHOUSE`, `14.sp` date, `10.sp` duration, `27.dp` `...` menu button -> `95×96.dp` white `8.dp`-radius popover with `Edit`/`Duplicate`/`Delete`), floating blurred dock (`269×87.dp`, `43.5.dp` radius, `60.dp` `#7A78FF` `+` FAB, Video & Photo buttons). | `:feature:projects` |
| **Frame 5** (`1:931`) | Exit Confirmation Modal | `50.dp` blurred 50% backdrop, centered `351×245.dp` white `18.dp`-radius dialog, `46.dp` `#FFE5E5` circle + `#FF0000` trash icon, `Are you sure?` (`18.sp` bold), `#7A7A7A` `14.sp` body, dual `94×35.dp` pills (`I'm sure` `#000000` fill / `#FFFFFF` text; `Cancel` `#7A7A7A/50%` stroke). | `:core:designsystem` (`VakEditConfirmDialog`) |
| **Frame 6** (`1:2270`) | Main Editor Workspace (`Edit`) | Top bar (Export button, `Edit` title, `✓` save/commit circle), Video Preview Canvas (`Settings` safe-zone toggle, `00:15 01:24` readout, Play/Pause, Fullscreen), Multi-Track Timeline (time ruler `0s/1s/5s/10s`, fixed center `2.dp` white playhead, `T` Text track pills with `#7A78FF` active border + trim ears, `+` clip insert circle, thumbnail filmstrip clips + `⇄` transition/split icon, `#25242C` Audio waveform track), 7-icon Bottom Action Bar (`Split`, `Filters`, `Audio`, `Canvas`, `Speed`, `Duplicate`, `Delete`). | `:feature:editor` |
| **Frame 7** (`1:2427`) | Filters Sub-Panel (`Filter`) | `VakEditSubPanelHeader` (`X`, `Filter`, `✓`), Video Preview, mini scrub bar (`00:12`–`00:25`), active clip filmstrip with `#7A78FF` trim border, horizontal `.cube` LUT strip (`None`, `Cinematic`, `Film`, `SL Kodak`, `SL Blue`, `8.dp` radius, `2.dp` white active border), tick-ruler intensity slider (`0–100%`) with center dot & `#7A78FF` indicator needle, bottom mode switcher dock with `#7A78FF` dot. | `:feature:editor` |
| **Frame 8** (`1:2212`) | Canvas Sub-Panel (`Canvas`) | `VakEditSubPanelHeader`, Video Preview with white crop frame, thick corner L-brackets, and `1.dp` dashed rule-of-thirds grid, inline Play + scrub bar, `Crop \| Fit` (adapted from `Crop \| Skew`) `#1C1C1E` toggle pill (`8.dp` radius), horizontal aspect ratio cards (`Free`, `1:1`, `4:5` active `#7A78FF`, `16:9`, `3:4`, `9:16`). | `:feature:editor` |
| **Frame 9** (`1:1971`) | Text Style Presets (`Style`) | `VakEditSubPanelHeader`, Video Preview with rendered text + subtitle + Fullscreen button, 5-tab Text Sub-Toolbar (`Text`, `Align`, `Color`, `Easing`, `Style` active `#7A78FF`), 2-column grid of cinematic title preset cards (`8.dp` radius). | `:feature:editor` |
| **Frame 10** (`1:2008`) | Text Align & Spacing (`Align`) | `VakEditSubPanelHeader`, Video Preview with `TextOverlayCanvas` selection box (white `1.dp` border, 4 pill handles, floating white `30.5.dp` Trash/Duplicate action pill), 5-tab Text Sub-Toolbar (`Align` active `#7A78FF`), 3 alignment buttons (`#272729`, `8.dp` radius), 3 gradient sliders (`#7A78FF → #E478FF`, `#191919` track, numeric readout) for Size (`TT`), Letter Spacing (`Aa↔`), Line Height (`↕≡`). | `:feature:editor` |
| **Frame 11** (`1:949`) | Audio / Music Sub-Panel (`Music`) | `VakEditSubPanelHeader`, Video Preview, floating `#272729` `12.dp`-radius Now Playing track card (`#7A78FF` icon tile, track title, `Original sound` subtitle, circular Play/Pause), `Music \| Effect` segmented pill (`8.dp` radius), `#7A78FF` `+` add button + horizontal mood category cards (`Mood` active `2.dp` white border, `Harmony`, `Travel`), bottom mode switcher dock. | `:feature:editor` |
| **Frame 12** (`1:2632`) | Speed Curve Editor (`Speed`) | `VakEditSubPanelHeader`, Video Preview, `Delete` / `#7A78FF` `48.dp` `+ Add` / `Preset` action row, horizontal preset curve chips (`8.dp` radius `#272729`, `#7A78FF` active border; *Montage*, *Hero*, *Bullet*, etc.), `SpeedCurveCanvas` (`#272729` `12.dp`-radius grid, `8x`..`1/8x`, dashed lines, center white playhead, `#7A78FF → #DC4CBD` Bezier spline + draggable nodes), clip filmstrip underneath. | `:feature:editor` |
| **Frame 13** (`1:2103`) | Speed Presets (`Speed`) | `VakEditSubPanelHeader`, Video Preview, `Delete` / `+ Add` / `Preset` row, `Undo | Pause | Redo` bar, clip filmstrip with `#7A78FF` speed-zone highlight + `1/4x`, `2x`, `1x` speed tags above dense/sparse vertical ticks, horizontal speed pill selector (`1/8x`..`8x`, active `#FFFFFF` pill with `#000000` text). | `:feature:editor` |
| **Frame 14** (`1:1482`) | Text Font Picker (`Text`) | `VakEditSubPanelHeader`, Video Preview with `TextOverlayCanvas` bounding box + floating white action pill, 5-tab Text Sub-Toolbar (`Text` active `#7A78FF`), vertical centered font-wheel selector (*Bebas Neue*, *Oswald* active `#7A78FF`, *Poppins*, *Lobster*, *Playfair*, *Raleway* with top/bottom alpha fade). | `:feature:editor` |
| **Frame 15** (`1:1404`) | Text Color & Effects (`Color`) | `VakEditSubPanelHeader`, Video Preview with colored text bounding box, 5-tab Text Sub-Toolbar (`Color` active rainbow ring), 3 source buttons (Spectrum, Eyedropper, Swatches `#272729` `8.dp` radius), contiguous horizontal color swatch strip (`12.dp` radius), 4 property rows (`Text` color pill, `Border` toggle pill, `Shadow` icon toggle, `Opacity` `%` readout). | `:feature:editor` |

---

## 6. Bundled Offline Asset Layout (`composeResources`)

Located under `:core:designsystem/src/commonMain/composeResources/` (shared across Android & iOS via Compose Multiplatform Resources):

```
composeResources/
├── font/
│   ├── inter_light.ttf            # OFL - Inter 300
│   ├── inter_regular.ttf          # OFL - Inter 400
│   ├── inter_medium.ttf           # OFL - Inter 500
│   ├── inter_bold.ttf             # OFL - Inter 700
│   ├── medula_one_regular.ttf     # OFL - VakEdit wordmark
│   ├── bebas_neue_regular.ttf     # OFL - Video overlay font
│   ├── oswald_medium.ttf          # OFL - Video overlay font
│   ├── poppins_semibold.ttf       # OFL - Video overlay font
│   ├── playfair_display_bold.ttf  # OFL - Video overlay font
│   ├── lobster_regular.ttf        # OFL - Video overlay font & "Origin" style
│   └── raleway_regular.ttf        # OFL - Video overlay font
├── files/
│   ├── luts/
│   │   ├── cinematic.cube         # CC0 3D LUT (17x17x17 or 33x33x33)
│   │   ├── film.cube              # CC0 3D LUT
│   │   ├── sl_kodak.cube          # CC0 3D LUT
│   │   ├── sl_blue.cube           # CC0 3D LUT
│   │   └── moody_bw.cube          # CC0 3D LUT
│   ├── audio/
│   │   ├── music_mood_liquid_honey.mp3    # CC0 bundled music track
│   │   ├── music_harmony_horizon.mp3      # CC0 bundled music track
│   │   ├── music_travel_drift.mp3         # CC0 bundled music track
│   │   ├── sfx_whoosh.wav                 # CC0 SFX
│   │   ├── sfx_shutter_click.wav          # CC0 SFX
│   │   └── sfx_cinematic_boom.wav         # CC0 SFX
│   └── demo/
│       └── lighthouse_sample.mp4          # Offline CC0 first-launch demo clip
└── drawable/
    └── (vector icons via Lucide Compose + sample filter/mood thumbnails)
```

---

## 7. Persistence & State Snapshot Architecture

- **Single Source of Truth:** `VideoProject` (`@Serializable`) contains:
  - `id: String`, `title: String`, `createdAtEpochMs: Long`, `updatedAtEpochMs: Long`
  - `aspectRatio: AspectRatio` (`FREE`, `RATIO_1_1`, `RATIO_4_5`, `RATIO_16_9`, `RATIO_3_4`, `RATIO_9_16`), `cropMode: CropMode` (`CROP`, `FIT`)
  - `clips: List<VideoClip>` (each with `id`, `sourceUri`, `sourceDurationMs`, `trimStartMs`, `trimEndMs`, `lutFilter: LutFilter`, `lutIntensity: Float`, `speedCurve: List<SpeedPoint>`)
  - `textLayers: List<TextLayer>` (id, text, startMs, endMs, fontId, fontSizeSp, letterSpacingEm, lineHeightMultiplier, alignment, textColorArgb, borderColorArgb, hasShadow, opacity, offsetXNorm, offsetYNorm, scale, rotationDeg)
  - `audioClips: List<AudioClip>` (id, assetPath, title, category, startMs, endMs, volume, fadeInMs, fadeOutMs, isSfx)
- **Undo/Redo Stack (`ProjectHistoryStore`):**
  - Pure Kotlin in `:core:domain` backed by `ArrayDeque<VideoProject>` capped at **30 snapshots** (`maxHistorySize = 30`).
  - Every committed tool action (`✓` or discrete timeline mutation) pushes a new snapshot and clears the redo stack; continuous slider/drag gestures emit live preview updates and commit once on gesture end (`onDragStopped`).
- **Auto-Save (`:core:database`):**
  - `ProjectEntity` stores indexed metadata (`id`, `title`, `updatedAtEpochMs`, `durationMs`, `coverUri`) + serialized JSON blob of `VideoProject` in Room KMP (`sqlite-bundled`) on Android, iOS, and Desktop (`~/Library/Application Support/VakEdit` on macOS, `%APPDATA%/VakEdit` on Windows).
  - On Web (`wasmJsMain`), `WebProjectRepository` persists serialized `VideoProject` records in **IndexedDB** (`vakedit_db` / `projects`) and local imported media blobs in **OPFS** (`opfs://...`) so drafts survive offline reloads.
  - `EditorViewModel` debounces `VideoProject` persistence every `800ms` and flushes immediately on `✓` commit or export.

---

## 8. Desktop (`jvm("desktop")`) & Web (`wasmJs`) Adaptive UX Contract

- **WindowSizeClass (`:core:designsystem`):**
  - `Compact` (`< 600.dp`): Existing mobile portrait single-column layout.
  - `Medium` (`600.dp..839.dp`): Adaptive tablet/half-window multi-column project grid and expanded preview spacing.
  - `Expanded` (`>= 840.dp`): Pro NLE **3-Pane Widescreen Workspace** in `:feature:editor` (Left: Media Bin / Bundled Audio / LUT & Text Presets; Center: Scalable Video Preview Canvas + Transport; Right: Context-sensitive Inspector Panel; Bottom full width: Multi-track Timeline with horizontal scrollbar, zoom slider, and right-click context menus).
- **Desktop & Web Input Ergonomics:**
  - Global `onPreviewKeyEvent` shortcuts (`Space` Play/Pause, `Cmd/Ctrl+Z` Undo, `Cmd/Ctrl+Shift+Z` Redo, `S` Split at playhead, `Delete`/`Backspace` remove selected item, `Left`/`Right` step 1 frame, `Cmd/Ctrl+E` Export).
  - Pointer hover highlights, horizontal/vertical resize cursors on trim handles and `VakEditSplitDivider`, and right-click context menus (`Split`, `Duplicate`, `Reset Speed`, `Lock/Unlock`, `Delete`).
  - Native macOS/Windows `MenuBar` (`File`, `Edit`, `View`) and OS file Drag-and-Drop in `composeApp/src/desktopMain`.
  - Web webpack/Vite dev server headers (`Cross-Origin-Opener-Policy: same-origin`, `Cross-Origin-Embedder-Policy: require-corp`), PWA `manifest.json`, and offline Service Worker (`sw.js`) in `composeApp/src/wasmJsMain`.

---

## 9. Optional Cloud-Sync Backend (`:server` — Kotlin Spring Boot)

The `:server` module is an optional, standalone **Kotlin 2.2 + Spring Boot 3.4.3** (Java 17) backend for multi-device JSON `VideoProject` backup and sync. Client modules (`:core:*`, `:feature:*`, `:preview-catalog`, `:composeApp`) remain 100% offline-first and have zero dependency on `:server`.

### 9.1 Stack & Infrastructure
- **Build & Runtime:** Gradle Kotlin DSL (`kotlin("jvm")`, `kotlinSpring`, `kotlinJpa`, `springBoot` `3.4.3`), isolated server builds via `settings.server.gradle.kts` / `-PserverOnly=true` + `infrastructure/docker/server.Dockerfile`, PostgreSQL 16 (`infrastructure/docker/docker-compose.server.yml` with `extra_hosts: ["host.docker.internal:host-gateway"]` and local `server/docker-compose.yml`), Flyway migrations (`V1__init.sql`, `V2__whisper_captions_and_styles.sql`), `100MB` Spring Boot multipart upload limit, SpringDoc OpenAPI (`/swagger-ui.html`, `/v3/api-docs`), Actuator (`/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`), and root discovery (`GET /` via `ServiceInfoController`).
- **Configuration (`server/src/main/resources/application.yml` & `.env.server.example`):** Parameterized via `APP_ENV`, `SERVER_PORT`, `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `LINKEDIN_CLIENT_ID`, `LINKEDIN_CLIENT_SECRET`, `JWT_SECRET`, `JWT_ISSUER`, `DB_URL`, `DB_USER`, `DB_PASSWORD`, `CORS_ORIGINS`, `SWAGGER_ENABLED`, and Whisper Studio settings (`WHISPER_API_BASE_URL`, `WHISPER_API_KEY`, `WHISPER_SERVICE_EMAIL`, `WHISPER_SERVICE_PASSWORD`, `WHISPER_DEFAULT_MODEL`, `WHISPER_TIMEOUT_SECONDS`). Enables `server.forward-headers-strategy: framework` (`X-Forwarded-Proto`, `X-Forwarded-Host`, `X-Forwarded-Prefix`), graceful shutdown, and Hikari pool limits.
- **Nginx & 3-Environment GitFlow CI/CD:** `infrastructure/nginx/shashankbisht.com.nginx.conf` proxies `/vakedit-dev/` (`127.0.0.1:8301`), `/vakedit-staging/` (`127.0.0.1:8302`), and `/vakedit/` (`127.0.0.1:8303`) with `X-Forwarded-Prefix` and `client_max_body_size 128M`. GitHub Actions workflows (`.github/workflows/server-ci.yml`, `.github/workflows/server-cd.yml`, `.github/workflows/android-ci.yml`) validate server tests, live PostgreSQL 16 integration tests, Docker build, `nginx -t`, KMP tests, and 3-flavor Android APKs across `development` → `staging` → `main` and deploy via `scripts/deploy-server.sh`.

### 9.2 Database Schema (`V1__init.sql` + `V2__whisper_captions_and_styles.sql`)
- `users`: `id` (UUID PK), `email` (unique), `display_name`, `avatar_url`, `bio`, `created_at`, `updated_at`.
- `user_auth_providers`: `id` (UUID PK), `user_id` (FK `ON DELETE CASCADE`), `provider` (`GOOGLE` | `LINKEDIN`), `provider_user_id`, unique `(provider, provider_user_id)`.
- `refresh_tokens`: `id` (UUID PK), `user_id` (FK `ON DELETE CASCADE`), `token_hash` (SHA-256 hex, unique), `expires_at`, `revoked`, `created_at`.
- `projects`: `id` (UUID PK), `user_id` (FK `ON DELETE CASCADE`), `title`, `project_json` (`JSONB`), `version` (`BIGINT` optimistic lock counter), `client_updated_at`, `created_at`, `updated_at`, `deleted_at` (nullable soft delete).
- `project_assets`: `id` (UUID PK), `project_id` (FK `ON DELETE CASCADE`), `asset_type` (`VIDEO` | `AUDIO` | `IMAGE`), `local_storage_path`, `storage_provider` (default `'LOCAL'`), `s3_bucket` (nullable, unused), `s3_object_key` (nullable, unused), `s3_region` (nullable, unused), `created_at`.
- `user_text_styles` (`V2`): `id` (UUID PK), `user_id` (FK `ON DELETE CASCADE`), `name`, `font_id`, `font_size_sp`, `letter_spacing_em`, `line_height_multiplier`, `alignment`, `text_color_argb`, `border_color_argb`, `has_shadow`, `opacity`, `scale`, `default_track_lane`, `animation_preset`, `created_at`, `updated_at`, `deleted_at`.
- `transcription_jobs` (`V2`): `id` (UUID PK), `user_id` (FK `ON DELETE CASCADE`), `project_id` (nullable FK), `whisper_job_id`, `whisper_media_file_id`, `whisper_result_id`, `status`, `language_mode`, `detected_language`, `caption_mode`, `style_preset`, `text_style_id`, `engine_timeline_json` (`JSONB`), `error_message`, `created_at`, `updated_at`.

### 9.3 REST Endpoints & Security Contract
All protected routes require `Authorization: Bearer <jwt>` (stateless `HS256` JWT Resource Server), enforce configurable CORS (`CORS_ORIGINS`), validate `projectJson` as a JSON object in `ProjectService`, and return RFC 7807 `ProblemDetail` (`application/problem+json`) on errors (`400`, `401`, `403`, `404`, `405`, `409`).

| Group | Method & Path | Auth | Behavior |
| :--- | :--- | :--- | :--- |
| **Auth** | `POST /api/v1/auth/oauth/{provider}` | Public | Verifies Google or LinkedIn token/code via `OAuth2TokenVerifier`, upserts `users` + `user_auth_providers`, issues `{ accessToken, refreshToken, expiresInSeconds, user }` |
| **Auth** | `POST /api/v1/auth/refresh` | Public | Validates & revokes previous refresh token, rotates new `{ accessToken, refreshToken }` |
| **Auth** | `POST /api/v1/auth/logout` | Public | Revokes active refresh token (`204 No Content`) |
| **Profile** | `GET /api/v1/users/me` | Bearer JWT | Returns current `UserProfileResponse` + `linkedProviders` |
| **Profile** | `PATCH /api/v1/users/me` | Bearer JWT | Updates `displayName`, `avatarUrl`, `bio` |
| **Profile** | `DELETE /api/v1/users/me` | Bearer JWT | Deletes user account and cascades tokens/projects (`204 No Content`) |
| **Projects** | `GET /api/v1/projects` | Bearer JWT | Paginated (`page`, `size`), excludes soft-deleted, optional `updatedAfter` delta filter |
| **Projects** | `GET /api/v1/projects/{id}` | Bearer JWT | Enforces owner check (`403` if non-owner, `404` if missing/deleted) |
| **Projects** | `POST /api/v1/projects` | Bearer JWT | Validates `projectJson` JSON object, persists `LOCAL` asset paths (`s3*` forced `null`), returns `201 Created` |
| **Projects** | `PUT /api/v1/projects/{id}` | Bearer JWT | Enforces owner check + `expectedVersion` optimistic lock (`409 Conflict` on mismatch), bumps `version` |
| **Projects** | `DELETE /api/v1/projects/{id}` | Bearer JWT | Soft-deletes project by setting `deleted_at` (`204 No Content`) |
| **Text Styles** | `GET / POST / PUT /{id} / DELETE /{id} /api/v1/text-styles` | Bearer JWT | Custom user text style presets CRUD & sync (`POST` upserts by optional client UUID; `DELETE` soft-deletes) |
| **Transcriptions** | `POST /api/v1/transcriptions/audio` | Bearer JWT | Multipart audio upload (`202 Accepted`), asynchronously uploads & polls Whisper Studio and maps segments/words into multi-layer `EngineTimelineResponse` JSON (`trackLane = 0, 1, 2`) |
| **Transcriptions** | `GET /api/v1/transcriptions/{id}`, `GET /api/v1/transcriptions` | Bearer JWT | Poll transcription status/result JSON (`403` for non-owner) or list paginated jobs |
| **Ops** | `GET /`, `GET /actuator/health/**`, `GET /actuator/info`, `GET /swagger-ui.html`, `GET /v3/api-docs` | Public | Service discovery JSON, liveness/readiness probes, and OpenAPI Swagger UI (`X-Forwarded-Prefix` aware) |


---

## 10. Android-First Advanced Preview Engine (Phase 12)

### 10.1 Non-negotiable boundaries

1. `:core:domain` remains platform-neutral. It owns project models, speed-curve math, and editor-facing ports only.
2. `:core:media-engine/commonMain` owns pure timeline scheduling and engine contracts. It must not import Android, Media3, EGL, OpenGL, or Compose platform APIs.
3. `:core:media-engine/androidMain` owns MediaCodec, SurfaceTexture, EGL/OpenGL ES, Android Surface lifecycle, PCM decode, AudioTrack, and Android preview DI.
4. `:feature:editor` continues to depend on `VideoPlayerPort`; it must not reference `AndroidPreviewEngine`, `AndroidEglPreviewRenderer`, or decoder implementation classes.
5. `:composeApp` assembles the Android implementation through Koin. The advanced preview remains feature-flagged and disabled by default until device validation passes.
6. The existing `VideoExporterPort` and Media3 Transformer exporter remain the export path. The preview renderer is not an export encoder.

### 10.2 Runtime pipeline

```mermaid
flowchart TD
    A[VideoProject] --> B[TimelineScheduler - commonMain]
    B --> C[TimelineFramePlan]
    C --> D[AndroidPreviewEngine]
    D --> E[Bounded Decoder Manager]
    E --> F[MediaCodec]
    F --> G[SurfaceTexture / OES]
    G --> H[AndroidEglPreviewRenderer]
    C --> H
    H --> I[EGL / OpenGL ES]
    I --> J[Preview Surface]
    C --> K[AndroidPreviewAudioMixer]
    K --> L[PCM mix and DSP]
    L --> M[AudioTrack]
    N[VideoPlayerPort] --> O[AndroidAdvancedVideoPlayer]
    O --> D
```

### 10.3 Thread ownership

- Main thread: Compose and Android lifecycle callbacks.
- Preview engine coroutine scope: project updates, playback commands, timeline evaluation, decoder orchestration.
- Dedicated GL dispatcher: EGL context, textures, shader programs, SurfaceTexture updates, and output presentation.
- MediaCodec callback thread: decoder output and codec lifecycle callbacks.
- Audio mixer IO scope: PCM mixing and blocking AudioTrack writes.
- IO/Default dispatchers: local asset reads, LUT parsing, and text/sticker rasterization.

Do not move GL calls to the main thread. Do not release the preview session merely because a Compose output surface is recreated; detach and attach the output independently.

### 10.4 Rollout and verification gates

- Keep `AndroidPreviewFeatureFlags.useAdvancedPreview` false by default.
- Require KMP/Android CI success before treating a code milestone as build-verified.
- Require Android instrumentation on emulator and physical devices for decoder, EGL, surface recreation, multi-layer composition, and audio playback.
- Measure dropped frames, memory, thermal behavior, decoder allocation, seek latency, and audio/video drift on representative devices.
- Keep the Media3 Transformer export path until a separately tested custom export pipeline is approved.

### 10.5 Known implementation gaps

See [`docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md`](docs/ANDROID_ADVANCED_PREVIEW_ENGINE.md) for the implementation inventory and limitations. In particular, freeze-frame image decoding, motion stabilization, overlapping multi-clip transitions, full HSL/curve grading, animated sticker playback/tracking, complete audio DSP, EGL context-loss recovery, and a custom export encoder remain future work. Do not claim these features are complete until they have implementations and tests.
