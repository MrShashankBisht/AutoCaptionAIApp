---
description: Phase 4 - Build custom Compose Multi-Track Timeline, Bezier Speed Curve, and Text Gesture canvases
---

# PHASE 4: INTERACTIVE TIMELINE, SPEED CURVE & TEXT GESTURE CANVASES

Read `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` first, produce an Implementation Plan Artifact, and execute Phase 4.

## EXECUTION STEPS
1. **Multi-Track Timeline Canvas (`:feature:editor/.../TimelineCanvas.kt`):**
   - Center-fixed vertical white playhead line with frame-accurate horizontal scrolling driven by a reactive `pixelsPerMs` zoom scale.
   - Pinch-to-zoom gesture smoothly scaling timeline resolution from frame-level detail to full-project overview.
   - Video clip track with async thumbnail filmstrip slots, active clip selection border, and left/right draggable trim handles with haptic tick hooks.
   - Synchronized Text overlay track (`T` pills) and Audio waveform bar track rendered cleanly beneath the video track.

2. **Bezier Speed Curve Editor (`:feature:editor/.../SpeedCurveCanvas.kt`):**
   - Interactive dark coordinate grid (`0.25x` to `4.0x` Y-axis, `0%` to `100%` clip duration X-axis).
   - Smooth cubic spline curve connecting draggable control nodes, `+` Add Point / Delete Point at playhead, `Reset`, and preset buttons (*Montage*, *Hero*, *Bullet*).

3. **Video Preview Overlay & Text Transform Canvas (`:feature:editor/.../TextOverlayCanvas.kt`):**
   - Pinch-to-scale, two-finger rotate, and drag gestures on active text layers.
   - Magnetic center snapping guides (vertical and horizontal purple guidelines that appear within `8.dp` of canvas center).
   - Selection bounding box with corner resize handle and quick-delete/edit badges.

4. **Register Isolated Previews in `:preview-catalog`:**
   - Add `TimelinePreview.kt`, `SpeedCurvePreview.kt`, and `TextOverlayPreview.kt` driven by `FakeVideoPlayerPort` and mock project data.

5. **Verification Gate:**
   - Run `./gradlew :feature:editor:assembleDebug :preview-catalog:assembleDebug` and ensure exit code `0`.
   - Update `PROJECT_STATE.md` with completed Phase 4 items.
