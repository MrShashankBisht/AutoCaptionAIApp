# Android Media Engine v2 — Execution Checklist

Branch: `feature/android-media-engine-v2`  
Architecture contract: [ANDROID_MEDIA_ENGINE_V2.md](./ANDROID_MEDIA_ENGINE_V2.md)

## M0 — Baseline and observability
- [ ] Establish reproducible source-media fixtures (1080p30, 1080p60, VFR, portrait, HDR if supported).
- [ ] Add playback/decode/render/seek/export timing instrumentation.
- [ ] Record filter-switch and paused-preview behavior.
- [ ] Measure 1/2/3-layer decoder and memory behavior on representative Android devices.
- [ ] Capture Perfetto traces and baseline report.
- [ ] Add repeatable manual/instrumented test checklist.

## M1 — Stabilize Media3
- [ ] Audit `applyEffectsForCurrentClip()` lifecycle and all call sites.
- [ ] Prototype dynamic effect update without stop/prepare.
- [ ] Validate paused-frame redraw on supported Media3 version.
- [ ] Cache parsed LUT and effect preparation data.
- [ ] Debounce intensity updates and avoid redundant effect instances.
- [ ] Centralize overlay/audio synchronization observations.
- [ ] Add regression tests for rapid filter changes and clip boundaries.

## M2 — Timeline core
- [ ] Add `TimelineTime` and `RationalFrameRate`.
- [ ] Add project-to-timeline compatibility adapter.
- [ ] Add `TimelineEvaluator` and active-layer query.
- [ ] Add `FrameScheduler` contract.
- [ ] Add transition evaluation.
- [ ] Add unit tests for frame rounding, trim, speed curve and overlaps.

## M3 — GPU compositor prototype
- [ ] Add EGL context and lifecycle owner.
- [ ] Add shader compiler and GLSL program cache.
- [ ] Add texture and FBO pools.
- [ ] Import one SurfaceTexture video frame.
- [ ] Add transform/crop and LUT shader.
- [ ] Add text/image texture layer and alpha blend.
- [ ] Present final FBO to preview Surface.
- [ ] Compare golden frames and frame-time metrics.

## M4 — Multi-layer composition
- [ ] Add two-video compositing.
- [ ] Add z-order, opacity and transform evaluation.
- [ ] Add text/sticker layers.
- [ ] Add cross dissolve prototype.
- [ ] Add memory-pressure and decoder-capability fallback.

## M5 — Custom decoding
- [ ] Add MediaExtractor adapter.
- [ ] Add MediaCodec decoder adapter.
- [ ] Add SurfaceTexture timestamp handoff.
- [ ] Add seek flush and frame request queue.
- [ ] Add bounded decoder pool.
- [ ] Add fallback to Media3 for unsupported devices.

## M6 — Effects and animation
- [ ] Define versioned effect graph and ordering semantics.
- [ ] Port existing LUT presets.
- [ ] Add brightness/contrast/saturation/blur/vignette.
- [ ] Implement MaskEffect and mask coordinate semantics.
- [ ] Add mask shader, feather, invert and keyframes.
- [ ] Add transitions and transform keyframes.
- [ ] Add preview/export parity tests.

## M7 — Audio
- [ ] Define audio clock and scheduler.
- [ ] Add multi-track mixing and gain envelopes.
- [ ] Add fade in/out, ducking and waveform cache.
- [ ] Test A/V sync under seek, speed ramp and clip boundary changes.
- [ ] Profile before deciding on Oboe/AAudio.

## M8 — Export
- [ ] Add immutable export snapshot and render planner.
- [ ] Keep Transformer path for supported current features.
- [ ] Prototype MediaCodec encoder input Surface.
- [ ] Add muxer timestamp and rotation/color metadata handling.
- [ ] Add audio mix and final mux.
- [ ] Verify frame count, duration, audio sync and golden-frame parity.

## M9 — Production hardening
- [ ] Build Android device/codec test matrix.
- [ ] Add thermal-aware adaptive preview policy.
- [ ] Add low-memory and background lifecycle handling.
- [ ] Add crash recovery and export cancellation tests.
- [ ] Run long-session soak tests.
- [ ] Document release fallback policy and measured performance.
