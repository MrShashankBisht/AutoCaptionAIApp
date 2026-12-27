# VakEdit Android Media Engine v2

Status: Proposed architecture and migration contract  
Target: Android-first creator editor, CapCut-class feature workflows  
Branch: `feature/android-media-engine-v2`

## 1. Goals

Build an Android-native, GPU-accelerated, non-destructive NLE engine while preserving the existing Kotlin Multiplatform domain, Compose UI, project history, storage, backend and AI integrations.

The target supports multi-track video/audio, text and image overlays, filters/LUTs, masks, transitions, keyframes, speed ramps, frame-accurate seeking, synchronized playback and deterministic export.

This is an incremental migration. The existing Media3 implementation remains the production fallback until the custom pipeline reaches feature parity and passes device tests.

## 2. Existing repository baseline

Inspected source files:
- `core/media-engine/.../player/AndroidVideoPlayer.kt`
- `core/media-engine/.../player/VideoPlayerSurface.android.kt`
- `core/media-engine/.../lut/AndroidLutEffectFactory.kt`
- `core/media-engine/.../frame/AndroidFrameExtractor.kt`
- `core/media-engine/.../export/AndroidVideoExporter.kt`
- `core/domain/.../port/VideoPlayerPort.kt`
- `feature/editor/.../EditorScreen.kt`
- `feature/editor/.../EditorViewModel.kt`
- `feature/editor/.../panel/FilterPanel.kt`
- `core/domain/.../model/VideoProject.kt`
- `core/domain/.../model/VideoOverlay.kt`
- `core/designsystem/.../theme/VakEditColors.kt`

Confirmed current behavior:
- Android preview uses Media3 ExoPlayer and TextureView.
- LUT filters are created with Media3 SingleColorLut.
- Frame extraction uses MediaMetadataRetriever with memory and disk caches.
- Export uses Media3 Transformer.
- The player owns primary playback plus companion audio and overlay video players.
- Filter application has a stop/reconfigure/prepare/seek path which can interrupt playback.
- The current project model has separate lists for clips, video overlays, text layers and audio clips.

Not independently verified: device runtime performance, codec concurrency, actual freeze frequency, or full feature parity of export.

## 3. Architecture principles

1. Timeline time, not ExoPlayer position, is the editing source of truth.
2. Domain and timeline evaluation remain pure Kotlin and Android-independent.
3. Preview and export share project evaluation and effect definitions.
4. GPU resources have explicit ownership and deterministic release.
5. Preview may adapt quality and drop late frames; export must preserve frame sequence.
6. Hardware decoder concurrency is bounded by runtime capability, not assumed.
7. Existing project JSON remains readable through versioned migrations.
8. Media3 remains a fallback until custom rendering is proven on a device matrix.

## 4. Technology decisions

| Concern | Initial choice |
|---|---|
| UI and state | Compose Multiplatform, StateFlow, Coroutines |
| Timeline | Pure Kotlin, integer microsecond time + rational frame rate |
| Existing playback | Media3 ExoPlayer adapter |
| Custom decode | MediaExtractor + MediaCodec |
| Decoder output | Surface + SurfaceTexture |
| GPU | EGL + OpenGL ES 3.0 + GLSL |
| Intermediate render | Reusable texture/FBO pool |
| Export baseline | Media3 Transformer |
| Advanced export | MediaCodec input Surface + MediaMuxer |
| Persistence | Existing Room KMP and versioned project serialization |
| Native code | C++/NDK only after profiling |
| Vulkan | Revisit only if measured requirements justify it |

## 5. Module boundaries

Start with package boundaries inside the existing modules. Split into Gradle modules only after interfaces stabilize.

```text
core/domain/
  model/
  timeline/
  effects/
  keyframes/
  commands/
  history/
  port/

core/media-engine/
  commonMain/
    timeline/
    scheduler/
    playback/
    render/
    effects/
    cache/
    export/
  androidMain/
    player/
    decoder/
    encoder/
    gpu/egl/
    gpu/texture/
    gpu/shader/
    gpu/compositor/
    audio/
    frame/
    export/
    storage/

feature/editor/
  EditorScreen
  EditorViewModel
  panel/
  canvas/
```

Potential later Gradle modules:
- `:core:timeline`
- `:core:media-runtime`
- `:core:gpu-renderer`
- `:core:audio-engine`
- `:core:media-cache`
- `:core:media-export`

Dependency rules:
- Domain must not depend on Android, Media3, EGL or Compose.
- Timeline evaluator must not depend on ExoPlayer.
- GPU renderer must not depend on UI or ViewModel.
- Export must consume immutable project/render snapshots, not ViewModels.
- Android implementations stay in `androidMain`.

## 6. Core APIs (proposed)

```kotlin
interface EditorEngine {
    val state: StateFlow<EditorEngineState>
    val playback: PlaybackEngine
    val timeline: TimelineController
    val effects: EffectController
    val audio: AudioController
    val export: ExportController
    suspend fun openProject(projectId: String)
    suspend fun closeProject()
    suspend fun release()
}

interface PlaybackEngine {
    val state: StateFlow<PlaybackSnapshot>
    suspend fun attach(project: TimelineProject)
    suspend fun play()
    suspend fun pause()
    suspend fun seek(position: TimelineTime, mode: SeekMode)
    suspend fun setPlaybackRate(rate: Float)
    suspend fun updateProject(project: TimelineProject, change: ProjectChange)
    suspend fun release()
}

interface PreviewRenderer {
    suspend fun attach(surface: PreviewOutput)
    suspend fun render(request: RenderRequest): RenderResult
    suspend fun detach()
}

interface VideoDecoder {
    suspend fun configure(asset: MediaAsset, output: DecoderOutput)
    suspend fun requestFrame(presentationTimeUs: Long)
    fun release()
}

interface ExportController {
    val progress: StateFlow<ExportState>
    suspend fun start(request: ExportRequest)
    suspend fun cancel()
}
```

Use `TimelineTime` as integer microseconds and `RationalFrameRate(numerator, denominator)`. Keep conversions centralized and avoid Float/Double as persisted timeline truth.

## 7. Timeline model

Evolve the existing `VideoProject` using a versioned adapter rather than immediately replacing the serialized model.

Target concepts:
- Track: id, type, z-order, visibility, mute, lock, items.
- TimelineItem: id, asset/source id, timeline start/duration, source in/out, transform, effects and keyframes.
- EffectInstance: stable type id, version, parameters and keyframes.
- Transition: two adjacent clip references, duration, type and parameters.

A `TimelineEvaluator` must return active clips/layers and evaluated properties for any timestamp without touching a player.

## 8. Rendering pipeline

```text
TimelineTime
  -> TimelineEvaluator
  -> FrameScheduler
  -> active source requests
  -> MediaExtractor / MediaCodec
  -> SurfaceTexture / external OES texture
  -> GPU texture import
  -> clip transform
  -> clip effects
  -> masks and alpha
  -> track compositing / transitions
  -> text and graphics
  -> final FBO
  -> preview Surface OR encoder input Surface
```

The render graph must define ordering semantics. The first implementation supports:
1. source decode and texture import
2. transform/crop
3. brightness/contrast/saturation
4. LUT
5. opacity and alpha blend
6. text/image overlay
7. basic cross dissolve

Later additions: blur, vignette, chroma key, masks, adjustment layers, motion tracking and advanced transitions.

Use pooled textures and FBOs. Avoid per-frame allocation and CPU bitmap readback in the playback path.

## 9. Mask feature contract

Mask is a non-destructive clip effect.

### Interaction
1. User selects a video clip in the timeline.
2. The clip contextual tool rail becomes active.
3. User taps **Mask**.
4. A bottom panel opens while preview and timeline remain visible.
5. User selects Circle, Rectangle, Linear, Mirror, Heart or Star.
6. The preview shows interactive mask bounds/handles.
7. Dragging the mask body changes its center; resize handles change scale; rotation control changes angle.
8. Feather softens the edge. Invert swaps the visible and hidden regions.
9. Keyframe adds a time-varying mask parameter.
10. Apply commits the effect to the selected clip; Reset clears current adjustments; Undo restores the prior project snapshot.

### Data model
```kotlin
data class MaskEffect(
    val shape: MaskShape,
    val centerX: Float,
    val centerY: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDegrees: Float,
    val feather: Float,
    val inverted: Boolean,
    val keyframes: List<MaskKeyframe>
)
```

Persist normalized coordinates, not screen pixels. Preview and export must evaluate the same MaskEffect. Define coordinate space, edge softness and inversion semantics before implementing the shader. UI gestures update transient preview state; Apply commits through the existing history/undo system.

## 10. Preview and export parity

Both paths consume the same:
- versioned project snapshot
- timeline evaluator
- evaluated transforms and keyframes
- effect definitions and ordering
- color/alpha semantics

Preview policy: adaptive resolution, interactive latency, frame dropping when late, cached intermediates.

Export policy: target resolution, deterministic timestamps, no intentional frame skipping, fixed project snapshot, encoded audio/video synchronization.

Keep Media3 Transformer for the baseline export until custom GPU output and audio muxing are validated.

## 11. Performance strategy

Instrument before optimization:
- decode latency
- render latency
- frame presentation time
- dropped frames
- active decoder count
- GPU texture/FBO memory
- cache hit ratio
- seek latency
- export throughput
- thermal and memory-pressure state

Initial engineering targets (to validate, not guarantees):
- stable 30fps 1080p preview on supported mid/high devices
- smooth timeline interaction at display refresh rate
- no unnecessary decoder restart for effect changes
- bounded texture and decoder resources
- predictable export memory

Use device capability detection, bounded decoder pools, adaptive preview resolution, proxy media, asynchronous thumbnails, cache invalidation by source/effect/transform hash, and thermal-aware quality reduction.

## 12. Migration phases

### M0 — Baseline and observability
Build a repeatable media test suite and record playback, seek, effect and export metrics on representative devices.

### M1 — Stabilize Media3
Fix filter interruption and paused-frame refresh, cache LUT data, debounce controls, centralize clock observations, improve overlay lifecycle. Do not replace ExoPlayer.

### M2 — Timeline core
Add TimelineTime, RationalFrameRate, TimelineEvaluator, active-layer resolution, transition evaluation and FrameScheduler contracts. Add a compatibility adapter from current VideoProject.

### M3 — GPU compositor prototype
Implement EGL context lifecycle, shader compiler, texture/FBO pool, one decoded video input, LUT, text/image layer, alpha blend and preview output.

### M4 — Multi-layer composition
Support two overlapping videos, z-order, transforms, opacity, text and image layers. Compare performance and memory with the Media3 baseline.

### M5 — Custom decoding
Introduce MediaExtractor/MediaCodec adapters, timestamped frame requests, seek flushing, bounded decoder pool and fallback routing.

### M6 — Effects and animation
Implement effect graph, LUT, color controls, blur, masks, keyframes and transitions.

### M7 — Audio engine
Centralize audio clock and scheduling; add multi-track mix, envelopes, fades, ducking and waveform cache. Evaluate Oboe/AAudio only if profiling warrants it.

### M8 — Shared export
Add export planner and custom encoder/muxer path only when the feature set exceeds Transformer capabilities. Verify audio/video timestamps and preview/export parity.

### M9 — Production hardening
Device matrix, thermal behavior, low-memory fallback, crash recovery, long-session stability, codec compatibility and release gates.

## 13. Acceptance gates

- Existing project files remain loadable.
- Existing editor features remain functional throughout migration.
- Mask can be added, previewed, keyframed, applied, undone and exported.
- Multi-layer preview uses one final compositor output.
- No unbounded decoder, texture or bitmap growth.
- Unsupported devices fall back without corrupting projects.
- Export and preview share effect semantics.
- Tests cover clip boundaries, seeking, keyframes, mask inversion/feather, transitions, audio sync and export timestamps.
- Performance claims are supported by device measurements.

## 14. Architecture decisions

- Keep Compose Multiplatform and the domain layer.
- Keep Media3 as a compatibility/fallback path.
- Use OpenGL ES 3.0 first; do not begin with Vulkan.
- Use MediaCodec for custom decode/encode when needed.
- Use Kotlin for orchestration; native code only for measured hotspots.
- Do not make the GPU compositor a dependency of the common UI.
- Migrate incrementally; no full rewrite.
