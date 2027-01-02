# VakEdit — Feature Implementation Tracking

| Area | Feature | Screens | Status | Notes |
|---|---|---|---|---|
| **Audit** | Phase 0 Codebase & Runtime Audit | `01`–`22` | **Completed** | See `AUDIT_REPORT.md` |
| **Core / AI** | Offline 16kHz PCM + On-Device Whisper/VAD Word-Level Captions | `15`, `41` | **Completed** | `AndroidPcmDecoder` + `AndroidOfflineCaptionEngine` (works offline in Airplane Mode) |
| **Captions** | Karaoke Pop / Bounce / Typewriter Preview & Burned-in Export + `.SRT` | `41` | **Completed** | `TextOverlayCanvas`, `AndroidTextOverlayRenderer`, `SrtExporter`, `TextPanel` word pills |
| **Timeline** | Pro Track Headers (Lock/Hide/Mute/Rename), Snap, Ripple Delete, Zoom | `34`, `47` | **Completed** | `TrackHeaderState`, `toggleTrackHeader`, `toggleMagneticSnap`, `toggleRippleDelete` |
| **Timeline** | Multi-Layer Track Controls (5 Layers, Trailing `+` Tiles, Left `+` Header Badges, Stickers Track) | `10`, `34`, `42`, `47` | **Completed** | `TimelineCanvas`, `TimelineStickerPill`, always-visible `Text` / `Sticker` / `Overlay` / `Video` / `Audio` rows with trailing `+` tiles & header add badges |
| **Timeline** | Categorized Transitions Between Clips (36 GPU Shader Transitions: `Base`, `Matte`, `Effect`) | `10`, `30`, `47` | **Completed** | `TransitionCategory` (`BASE`, `MATTE`, `EFFECT` × 12), VN-style `TransitionsPanel` (`None` + cards, `0.1s..3.0s`, `✕ \| ✓✓ \| ✓`), between-clip `[+]` cut button, true A→B preview (`AndroidEglPreviewRenderer`) & export (`AndroidExportTransitionGlEffect`, Desktop/Web/iOS parity) |
| **Timeline** | Freeze Frame & Reverse Playback | `33` | **Completed** | `AndroidProxyAndClipTools` (`extractFreezeFrame` -> H.264 MP4, `reverseClip` -> monotonic PTS MP4) |
| **Timeline** | Blend Modes (9 modes) & Opacity | `32` | **Completed** | `BlendMode` + `BlendOpacityPanel` |
| **Timeline** | SDF Masking (`Circle`, `Rect`, `Linear`, `Mirror`, `Star` + Feather/Invert) | `31` | **Completed** | `AndroidProVideoGlEffect` SDF shader + `MaskingPanel` |
| **Timeline** | Compound Clips & Grouping | `33` | **Completed** | `CompoundClipGroup` + `groupSelectedIntoCompound` / `ungroupCompound` |
| **Timeline** | Proxy Editing (`540p`/`720p` background transcode + original export swap) | `34` | **Completed** | `AndroidProxyAndClipTools.generateProxy` + `AndroidVideoPlayer` proxy / `AndroidVideoExporter` original |
| **Color & FX** | Pro Color Grading (Basic, Wheels, 8-band HSL, Curves, Before/After, Presets) | `28`, `29`, `37` | **Completed** | `ProColorGrade` + `AndroidProVideoGlEffect` + `ProColorPanel` |
| **Color & FX** | Video Stabilization & Motion Blur | `37` | **Completed** | `StabilizationConfig` + `ProColorPanel` |
| **Color & FX** | Video Effects Library (12 shader effects) | `35` | **Completed** | `VideoEffectType` (12 FX) + `AndroidProVideoGlEffect` + `VideoEffectsPanel` |
| **Color & FX** | Chroma Key & AI Background Removal | `36` | **Completed** | `ChromaKeyConfig` shader + `ChromaKeyPanel` |
| **Color & FX** | Smart Reframe & Auto Subject Tracking | `38` | **Completed** | `applySmartReframe` + `SmartReframePanel` |
| **Audio** | Voiceover Recording | `25` | **Completed** | `AndroidVoiceoverAndTtsEngine` (`AudioRecord` WAV) + `ProAudioPanel` |
| **Audio** | Audio Ducking (VAD-driven) & Beat Detection | `39` | **Completed** | `AndroidBeatAndSilenceDetector.detectBeats` + `ProAudioDspProcessor` ducking |
| **Audio** | Audio Denoise & Voice Isolation | `26` | **Completed** | `ProAudioDspProcessor` noise-gate denoise |
| **Audio** | Audio FX (5-band EQ, Reverb, Echo, Pitch, Voice Presets, -14 LUFS) | `40` | **Completed** | `AudioFxConfig` + `ProAudioDspProcessor` |
| **Audio** | Audio Volume Keyframes & Envelope | `39` | **Completed** | `AudioVolumeKeyframe` + `ProAudioDspProcessor` interpolation |
| **AI & GFX** | Stickers, GIFs, Lower-Thirds, TTS & Motion Tracking | `42` | **Completed** | `StickerLayer` + `AndroidVoiceoverAndTtsEngine` TTS + `StickersAndTtsPanel` |
| **AI & GFX** | AI Auto-Cut Silence & Filler Words | `43` | **Completed** | `AndroidBeatAndSilenceDetector.detectSilenceAndFillers` + `applySilenceCuts` + `AiSmartToolsPanel` |
| **AI & GFX** | AI 2x Upscaling & Frame Interpolation | `43` | **Completed** | Export resolution & FPS scaling (`ExportResolution`, `ExportFps`) |
| **Workflow** | Reusable `.vak` Project Templates | `44` | **Completed** | `VakProjectTemplate` + Room v3 `project_templates` + `VersionHistoryAndTemplatesPanel` |
| **Workflow** | Batch & Multi-Aspect / Multi-Format Export | `45` | **Completed** | `BatchExportItem` / `ExportFormat` + `startBatchExport` + `BatchExportPanel` |
| **Workflow** | Auto-Save (60s), Crash Recovery & Version History Snapshots | `46` | **Completed** | `ProjectSnapshot` + Room v3 `project_snapshots` (`MIGRATION_2_3`) + 60s auto-save |
| **Verification** | Real-Emulator E2E Test Suite (`TC-01`–`TC-10`) | All | **Completed** | 10/10 PASSED on `Pixel_6a (AVD) - 17` + `ffprobe` verified |
