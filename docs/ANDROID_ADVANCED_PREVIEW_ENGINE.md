# Android Advanced Preview Engine

## Purpose

This document records the Android-first advanced preview engine work on the `ChatGpt-CodeChanges` branch. The implementation is incremental and remains behind a feature flag until the complete Android build and device test matrix is green.

The existing Media3 player and exporter remain available. The new preview engine is an alternative implementation of the existing domain-facing `VideoPlayerPort`; the editor feature module does not depend on Android codec, EGL, OpenGL, or audio classes.

## Architecture

```mermaid
flowchart TD
    Project[Immutable VideoProject] --> Scheduler[Common TimelineScheduler]
    Scheduler --> Plan[TimelineFramePlan]
    Plan --> Engine[AndroidPreviewEngine]
    Engine --> DecoderPool[Bounded Decoder Manager]
    DecoderPool --> Codec[MediaCodec]
    Codec --> DecoderSurface[Surface + SurfaceTexture]
    DecoderSurface --> OES[External OES Textures]
    OES --> Renderer[AndroidEglPreviewRenderer]
    Plan --> Renderer
    Renderer --> EGL[EGL / OpenGL ES 2]
    EGL --> Preview[Preview SurfaceView]
    Plan --> Mixer[AndroidPreviewAudioMixer]
    Mixer --> PCM[PCM Decode and Mix]
    PCM --> Track[Android AudioTrack]
    Editor[EditorViewModel] --> Port[VideoPlayerPort]
    Port --> Adapter[AndroidAdvancedVideoPlayer]
    Adapter --> Engine
    Export[VideoExporterPort] --> Transformer[Existing Media3 Transformer Exporter]
```

### Module boundaries

- `:core:domain`: owns immutable project models, editor ports, and speed-curve math.
- `:core:media-engine/commonMain`: owns preview-engine contracts and pure timeline scheduling.
- `:core:media-engine/androidMain`: owns MediaCodec, SurfaceTexture, EGL/OpenGL ES, AudioTrack, Android surfaces, and Android dependency injection.
- `:feature:editor`: continues to use `VideoPlayerPort`; it does not import Android preview implementation types.
- `:composeApp`: assembles the Android implementation through Koin.
- `:core:media-engine` remains one Gradle module for now. Package boundaries are used instead of prematurely splitting Gradle modules.

## Implemented building blocks

### 1. Timeline scheduling

`TimelineScheduler` is pure Kotlin. It resolves a timeline position into:

- the active primary video clip and its source timestamp;
- active video overlays ordered by z-index;
- active audio clips ordered by track lane;
- active text layers and sticker layers;
- clip transition progress and project crop mode.

Source-time mapping uses the existing `EvaluateSpeedCurveUseCase`. End boundaries are exclusive to prevent two adjacent clips from being active at the same instant.

### 2. Android decode and output

- `AndroidMediaCodecVideoDecoder` owns Android hardware/software decoder sessions.
- Decoder output is sent to a `Surface` backed by a `SurfaceTexture` and external OES texture.
- `AndroidEglPreviewRenderer` owns EGL and OpenGL resources on a dedicated single-thread dispatcher.
- The preview engine bounds active video decoder sessions to avoid unbounded codec allocation.
- Output attachment and detachment are separate from preview-session open and close. A recreated Compose surface should not automatically destroy the project session.

### 3. GPU composition

The current GLES preview path includes:

- primary video and video overlay composition;
- crop and fit framing;
- clip transforms and transform keyframes;
- video overlay opacity, fade-in, fade-out, and rounded corners;
- normal, multiply, and screen blend modes;
- 3D LUT upload and intensity blending;
- exposure, contrast, saturation, temperature, tint, highlights, shadows, vibrance, vignette, sharpen, and lift/gamma/gain controls;
- selected real-time effects, including film grain, VHS, light leaks, chromatic aberration, blur, glow, edge flash, glitch, bokeh, camera shake, zoom shake, and handheld motion;
- chroma-key alpha and spill suppression;
- animated mask keyframes;
- rasterized text and static sticker bitmap overlays with transform keyframes.

LUT textures are downsampled to a bounded upload size when necessary. Text and sticker bitmaps are cached and uploaded as GPU textures rather than recreated for every frame.

### 4. Audio playback

`AndroidPreviewAudioMixer` decodes source audio to mono PCM, maps clip and overlay speed curves to source time, mixes active tracks, and writes stereo float PCM to `AudioTrack`.

Implemented audio processing includes:

- per-track volume, mute, fade-in, and fade-out;
- video clip and overlay audio;
- audio clip volume keyframes;
- a five-band peaking EQ;
- basic echo and reverb;
- voiceover-driven ducking with configurable attack, release, and attenuation.

The current ducking detector is a simple signal-level threshold, not a trained voice activity detector. The current implementation does not yet provide pitch-preserving time stretch, advanced denoising, LUFS normalization, or all voice presets.

### 5. Editor integration and export

`AndroidAdvancedVideoPlayer` adapts the new engine to the existing `VideoPlayerPort`. Koin selects it only when `AndroidPreviewFeatureFlags.useAdvancedPreview` is enabled. The flag remains **off by default** until device verification is complete.

`TimelineScheduler` evaluates A → B transition windows via `TransitionTimelineMath`, exposing `transitionIncomingVideo`, `activeTransition`, and eased progress across `CENTER_AT_CUT`, `START`, and `END` alignments. `AndroidPreviewEngine` keeps both adjacent clip decoders primed/synced during cut windows (`MAX_ACTIVE_VIDEO_DECODERS = 4`), `AndroidEglPreviewRenderer` composites Clip A and Clip B offscreen FBO textures using `AndroidTransitionGlsl` (all 36 `Base`/`Matte`/`Effect` shader IDs), and `AndroidPreviewAudioMixer` crossfades adjacent clip PCM audio over transition cut boundaries.

Export runs on `AndroidVideoExporter` / Media3 Transformer with a global `AndroidExportTransitionGlEffect` (positioned before `OverlayEffect`) executing the exact shared `AndroidTransitionGlsl` shader across cut windows alongside `GainAndFadeAudioProcessor` audio crossfades.

## Thread and lifecycle model

| Work | Owner |
|---|---|
| Compose UI and lifecycle callbacks | Main thread |
| Project commands and playback coordination | Preview engine coroutine scope |
| EGL, GL textures, shader work, output surfaces | Dedicated GL dispatcher |
| MediaCodec decode callbacks | Codec callback thread |
| PCM mixing and AudioTrack writes | Audio mixer IO scope |
| LUT and local asset reads | IO dispatcher |
| Text and sticker bitmap rasterization | Default worker dispatcher |

The engine distinguishes:

1. opening or updating a project session;
2. attaching or detaching a preview output;
3. seeking and playback control;
4. closing the engine session and releasing resources.

## Current limitations and next milestones

The following are intentionally not claimed as complete:

1. Freeze-frame image decoding and rendering still need a dedicated still-image decoder path.
2. Motion stabilization needs motion analysis or tracked transform data; the current preview does not claim full stabilization.
3. Overlapping A → B multi-clip transition composition (36 `Base`, `Matte`, and `Effect` shaders) and cut audio crossfading are implemented in `TimelineScheduler`, `AndroidPreviewEngine`, `AndroidEglPreviewRenderer`, `AndroidPreviewAudioMixer`, and `AndroidExportTransitionGlEffect`. (Device benchmark profiling remains open.)
4. Full HSL/curve grading and complete parity with every existing color-grade field remain future work.
5. Animated GIF/sticker playback and sticker tracking are not implemented; current sticker rendering is static bitmap composition.
6. Audio pitch-preserving time stretch, denoising, loudness normalization, full voice presets, and calibrated audio-master clock synchronization remain future work.
7. Advanced blend modes beyond normal, multiply, and screen need additional shader implementations.
8. EGL context-loss recovery and a broader device capability/fallback matrix need hardening.
9. Export still uses Media3 Transformer; a custom GPU encoder path is a separate future milestone.
10. Performance targets must be measured on representative low-, mid-, and high-tier Android devices. No frame-rate or latency target is considered verified merely because the code compiles.

## Verification

Run the Android media-engine unit and compilation checks:

```bash
./gradlew :core:domain:jvmTest
./gradlew :core:media-engine:desktopTest
./gradlew :core:media-engine:assembleDebug
./gradlew :core:media-engine:testDebugUnitTest
```

Run Android instrumentation tests on a supported emulator/device:

```bash
./gradlew :core:media-engine:connectedDebugAndroidTest
```

The preview instrumentation tests require a local test video fixture at `/data/local/tmp/speech_720p.mp4`. Stage that fixture on the emulator before running the tests.

Build the full app flavors:

```bash
./gradlew :composeApp:assembleDevelopmentDebug
./gradlew :composeApp:assembleStagingDebug
./gradlew :composeApp:assembleProductionDebug
```

The CI workflow on this branch is the final authority for compile and test status. At the time this document was added, the latest KMP/Android CI run was still in progress; do not interpret this document as a green test report.

## Rollout rule

Do not enable `useAdvancedPreview` by default until:

- Android main and instrumentation test suites pass;
- preview playback, seek, filter changes, text, stickers, overlays, and audio are verified on physical devices;
- surface recreation and background/foreground lifecycle are verified;
- decoder count, memory, dropped frames, audio/video drift, and thermal behavior are measured;
- export output remains correct using the existing Transformer path.
