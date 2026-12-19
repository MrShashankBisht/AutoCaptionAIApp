# VakEdit — Real-Emulator Verification & Test Report

**Test Date:** 2026-12-19  
**Emulator Device:** `emulator-5554` (`Pixel_6a`, `sdk_gphone16k_arm64`, Android 16 / API 36, 16KB page size)  
**Test Suites Executed:**
1. `./gradlew :core:domain:desktopTest :core:database:desktopTest :feature:editor:testDebugUnitTest :composeApp:assembleDevelopmentDebug --no-daemon` → **PASS**
2. `./gradlew :core:media-engine:connectedDebugAndroidTest --no-daemon` → **10/10 PASSED, 0 skipped, 0 failed** (`VakEditEmulatorE2ETest`)
3. Live UI Airplane-Mode Offline Audio-to-Text test on `com.vakedit.app.dev` → **PASS** (0 crashes/ANRs in `logcat`)

---

## E2E Test Case Results (`TC-01` through `TC-10`)

| ID | Test Case | Emulator Verification & Evidence | Status |
|---|---|---|---|
| **TC-01** | **Project Lifecycle & Auto-Save** | `tc01_projectLifecycleAndSnapshotRestore`: Created 2-clip project, encoded `ProjectSnapshot` via `ProjectCodec`, mutated timeline, restored snapshot, verified clip count & `ProjectHistoryStore.state.value.canUndo`. | **PASS** |
| **TC-02** | **Offline Audio-to-Text → Word-Level Karaoke Captions** | Tested live in Airplane Mode (`com.vakedit.app.dev` showed `"Generated 1 offline word-level captions (en)"` + `Karaoke Pop` + word pills) AND `tc02_offlineWhisperKaraokeCaptionsAndExportSrt` exported `TC02_Captions.mp4` + valid `.SRT`. | **PASS** |
| **TC-03** | **Transitions, Blend Modes & Masking** | `tc03_transitionsBlendModesAndMaskingExport`: `Dissolve` (0.8s) + `Screen` blend @ 80% + `Circle` mask (24% feather) rendered via `AndroidProVideoGlEffect` to `TC03_TransitionsMask.mp4` (`1280x720`). | **PASS** |
| **TC-04** | **Freeze, Reverse, Compound & Pro Timeline** | `tc04_freezeReverseCompoundAndUndoRedo`: Extracted 2.0s H.264 freeze clip, reversed clip (muted, monotonic PTS), grouped `CompoundClipGroup`, toggled Lock/Snap/Ripple + Undo, exported `TC04_FreezeReverse.mp4`. | **PASS** |
| **TC-05** | **Proxy Workflow (4K)** | `tc05_proxy4kGenerationAndOriginal4kExport`: Generated `720p` proxy from 4K source (`sample_4k.mp4`), exported 4K `TC05_4K_Export.mp4`; `ffprobe` verified `3840x2160` (original media used, not proxy). | **PASS** |
| **TC-06** | **Color Grading, Effects, Chroma Key & Reframe** | `tc06_colorGradingEffectsChromaKeyAndReframe`: Applied `ProColorGrade` + `Film Grain` + `Chroma Key` (`0xFF00B140`) + `9:16` Smart Reframe, exported `TC06_ColorFxReframe.mp4` (`720x1280`). | **PASS** |
| **TC-07** | **Voiceover, Ducking, Beat Detection & Audio FX** | `tc07_ttsVoiceoverDuckingBeatDetectionAndAudioFx`: Synthesized TTS voiceover, ran `detectBeats`, enabled `AudioDuckingConfig(-12dB)`, applied 5-band EQ + Denoise + Podcast + `-14 LUFS`, exported `TC07_AudioPro.mp4`. | **PASS** |
| **TC-08** | **AI Auto-Cut Silence & Filler Words** | `tc08_aiAutoCutSilenceAndFillers`: Ran `detectSilenceAndFillers` on `speech_720p.mp4` (`-30dB`, `300ms` threshold) and verified cut candidate generation. | **PASS** |
| **TC-09** | **Templates & Batch Multi-Aspect Export** | `tc09_templatesAndBatchMultiAspectExport`: Serialized/decoded `VakProjectTemplate` and batch-exported `9:16` (`720x1280`) + `1:1` (`720x720`) MP4s. | **PASS** |
| **TC-10** | **Error & Edge-Case Resilience** | `tc10_errorAndEdgeCaseResilience`: Verified graceful failure on missing source file, rapid `AndroidVideoPlayer.seekTo` + `release()` with zero crashes/ANRs in `logcat`. | **PASS** |

---

## `ffprobe` Media Output Verification

- **`TC02_Captions.mp4`** (pulled from `/sdcard/Movies/VideoEditor/TC02_Captions.mp4`):
  - Video: `codec_name=h264`, `width=1280`, `height=720`, `r_frame_rate=25/1`
  - Audio: `codec_name=aac`, `sample_rate=44100`
  - Container: `duration=4.017052s`, `size=206083` bytes
- **`TC05_4K_Export.mp4`** (pulled from `/sdcard/Movies/VideoEditor/TC05_4K_Export.mp4`):
  - Video: `codec_name=h264`, `width=3840`, `height=2160`, `r_frame_rate=30/1`
  - Audio: `codec_name=aac`, `sample_rate=44100`
  - Container: `duration=2.507755s`, `size=19181040` bytes
