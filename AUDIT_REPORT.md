# VakEdit — Phase 0 Codebase & Runtime Audit Report

**Audit Date:** 2026-12-19  
**Target Device:** Android Emulator `emulator-5554` (`Pixel_6a` / `sdk_gphone16k_arm64`, `com.vakedit.app.dev`)  
**Build & Test Baseline:**
- `./gradlew :composeApp:assembleDevelopmentDebug --no-daemon` → **PASS** (18s)
- `./gradlew :core:domain:desktopTest :feature:editor:testDebugUnitTest --no-daemon` → **PASS**
- Emulator launch & navigation (`OnboardingScreen` → `ProjectsDashboardScreen` → `EditorScreen` with `LIGHTHOUSE` project) → **PASS** (0 crashes/ANRs in `logcat`)

---

## 1. Existing Screens & Features Audit

| Screen / Feature | Status | Runtime / Code Findings |
|---|---|---|
| **Splash & Onboarding (`01`, `02`)** | **Working** | Renders Dark Studio theme, brand mark, feature cards, "Start Creating" CTA, and "Sign in to VakEdit Cloud". Verified on emulator. |
| **Cloud Sign-In & Profile (`03`, `04`)** | **Working (Cloud)** | `VakEditCloudService` implements Google OAuth + JWT + Room sync. Not usable offline. |
| **Projects Dashboard (`05`–`07`)** | **Working** | Displays `LIGHTHOUSE` seeded demo project, context menu, delete confirmation, and new project FAB. Verified on emulator. |
| **Media Picker (`08`, `09`)** | **Working** | `AndroidMediaPicker` queries MediaStore Recents & Albums. |
| **Editor Workspace (`10`)** | **Working (Base)** | `AndroidVideoPlayer` (Media3 `ExoPlayer`) plays multi-clip timeline, `TimelineCanvas` supports split/trim/reorder, 30-step `ProjectHistoryStore` Undo/Redo, and `CanvasPanel` aspect/crop. Missing v2 pro track headers (Lock/Hide/Mute/Rename), Magnetic Snap, Ripple Delete, Proxy mode. |
| **LUT Filters (`11`)** | **Working (Base)** | `AndroidLutEffectFactory` parses `.cube` 3D LUTs via `CubeLutParser` and applies `SingleColorLut` in preview & export. Missing Pro Color Adjust (Exposure/Contrast/Highlights/Shadows/etc.), Color Wheels, HSL, RGB Curves, Before/After wipe. |
| **Speed Curve & Standard (`12`, `13`)** | **Working** | `EvaluateSpeedCurveUseCase` + `SpeedCurveCanvas` (5-point Bezier, 1/8x–8x) wired to `ExoPlayer` and `Transformer` `SpeedChangeEffect`. |
| **Audio Mixer (`14`)** | **Working (Base)** | `AudioPanel` supports Music, SFX, Device import, `Extract` (`AndroidAudioExtractor` demuxes to `.m4a`), volume, mute, fade in/out. Missing Voiceover recording, Audio Denoise, Ducking, Beat Detection, 5-band EQ/FX/Voice Changer, Volume Keyframes. |
| **Audio-to-Text / Whisper (`15`)** | **Broken (Offline)** | **Critical Gap:** Tapping `Audio→Text` on emulator immediately shows `"Sign in via Google on the Projects screen to run AI Auto Captions"`. `AutoCaptionPort` is only implemented by `VakEditCloudService` (requires auth + network). No on-device Whisper engine exists. `TextLayer` lacks word-level timestamps (`words`) and karaoke animation styles. |
| **Text Styling & Keyframes (`16`–`18`)** | **Working (Base)** | 10+ bundled OFL fonts, color swatches, alignment, spacing, opacity, scale, rotation, and `LayerKeyframe` animation in `TextOverlayCanvas` & `AndroidTextOverlayRenderer`. Missing `.SRT` export, word-level editing, Karaoke Pop/Bounce/Typewriter. |
| **Export Sheet (`19`–`22`)** | **Working (Base)** | `AndroidVideoExporter` (Media3 `Transformer`) renders H.264/AAC MP4 at `720p`/`1080p`/`4K` and `24`/`30`/`60` fps to `Movies/VideoEditor`. Missing Batch/Multi-Aspect export, GIF/MP3/WAV/WebM Alpha formats, and `ffprobe`-verified burned-in karaoke captions. |

---

## 2. Deep-Audit: Audio-to-Text (Whisper → Timeline → Export)

1. **Audio Extraction (`AndroidAudioExtractor`):** Works offline using `MediaExtractor` + `MediaMuxer` to `.m4a`, **but** does NOT decode/resample to 16kHz mono PCM for Whisper inference.
2. **Transcription Engine (`AutoCaptionPort`):** Bound solely to `VakEditCloudService` (`NetworkModule.kt:42`). Fails offline or when unauthenticated (`EditorViewModel.kt:2030`).
3. **Word-Level Timestamps:** `TextLayer` (`core/domain/model/TextLayer.kt`) only stores segment-level `startMs`/`endMs` and `text: String`. No `CaptionWord` model (`text`, `startMs`, `endMs`) exists.
4. **Preview & Export Rendering:** `TextOverlayCanvas` and `AndroidTextOverlayRenderer` render static `TextLayer` text per frame; neither supports active-word highlighting (`Karaoke Pop`, `Bounce`, `Typewriter`) nor `.SRT` subtitle file generation.

---

## 3. Architectural Plan Going Forward

1. **Stage A — Offline Whisper & Word-Level Karaoke Captions (`TC-02`, `TC-10`):**
   - Implement an on-device Android Whisper / Speech-to-Text + VAD-aligned word-timestamp engine (`OfflineWhisperCaptionEngine`) with 16kHz mono PCM decoding (`MediaExtractor` + `MediaCodec`), bundled/cached Whisper tiny.en/base model or JNI/TFLite/ONNX/Android Speech+DSP fallback when model weights are absent, producing deterministic **word-level timestamps** offline in Airplane Mode.
   - Extend `TextLayer` with `words: List<CaptionWord>`, `captionAnimation: CaptionAnimationStyle` (`NONE`, `KARAOKE_POP`, `BOUNCE`, `TYPEWRITER`), `highlightColorArgb: Long`, `backgroundColorArgb: Long?`.
   - Render active-word highlights in `TextOverlayCanvas` (preview) and `AndroidTextOverlayRenderer` (per-frame burned-in MP4 export), plus `.SRT` export and word-pill editing UI.
2. **Stage B — Auto-Save, Version History & Pro Timeline (`TC-01`, `TC-03`, `TC-04`, `TC-05`):**
   - 60s auto-save + named `ProjectSnapshot` persistence in Room (`version = 3` migration) + crash recovery.
   - Per-track headers (`T1`, `V1`, `O1`, `A1`: Lock, Hide, Mute, Rename), Magnetic Snap, Ripple Delete, Multi-select, Timeline Zoom.
   - Transitions (`Dissolve`, `Fade`, `Wipe`, `Zoom`, `Glitch`, `Whip Pan`, `Slide`, `Spin`, `Blur`, `Crossfade`), Blend Modes (9 modes + opacity), SDF Masks (`Circle`, `Rectangle`, `Linear`, `Mirror`, `Star` + feather/invert/keyframes), Freeze Frame, Reverse Playback, Compound Clips, and 540p/720p Proxy Generation with seamless original-media swap on export.
3. **Stage C — Pro Color, Video FX, Chroma Key, Stabilization & Smart Reframe (`TC-06`):**
   - OpenGL ES shader pipeline (`GlEffect` / `BaseGlShaderProgram` in Media3) for Basic Color Adjust, Lift/Gamma/Gain Color Wheels, 8-band HSL, RGB Curves, Before/After split, Stabilization, Motion Blur, 12 Video Effects (`Camera Shake`, `Film Grain`, `VHS`, `Chromatic Aberration`, `Glitch`, etc.), Chroma Key + AI Subject Segmentation, and Smart Reframe (`16:9` → `9:16` / `1:1` / `4:5`).
4. **Stage D — Pro Audio, Stickers/TTS/Tracking, AI Smart Cut, Templates & Batch Export (`TC-07`, `TC-08`, `TC-09`):**
   - Voiceover (`AudioRecord` synced to timeline), Audio Ducking (VAD-driven), Beat Detection (onset energy), Denoise (spectral gate), 5-band EQ + Reverb/Echo/Pitch/Voice Presets + `-14 LUFS` Normalization, Audio Volume Keyframes.
   - Stickers/GIFs/Lower-Thirds, Android `TextToSpeech` to timeline audio, Motion Tracking, AI Auto-Cut Silence & Filler Words, AI 2x Upscale / Frame Interpolation (with capability gating), `.vak` Templates, and Batch Multi-Aspect & Multi-Format (`MP4`, `GIF`, `MP3`, `WAV`) Export.
