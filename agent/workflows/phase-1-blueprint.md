---
description: Phase 1 - Generate ARCHITECTURE_CONTRACT.md and PROJECT_STATE.md orchestration ledgers
---

# PHASE 1: DEEP PROJECT UNDERSTANDING & BLUEPRINT GENERATION

Initialize the **VakEdit Offline KMP Video Editor** workspace by creating our foundational architectural contracts and orchestration ledger before writing application code.

## EXECUTION STEPS
1. **Analyze the Full Product Scope:**
   - Offline-first KMP + Compose Multiplatform video editor (Android + iOS) with zero network access and 100% free bundled assets.
   - **Home & Media Flow:** Projects Dashboard (saved drafts with thumbnail, title, date, rename/duplicate/delete), Exit Confirmation Modal (*"Are you sure?"*), and Offline Media Picker (Recents/Albums tabs, numbered multi-select order badges `1, 2, 3...`, clip duration overlays, and sticky `Create` CTA).
   - **Main Editor Workspace:** Top bar (`X`, Undo/Redo, Export resolution/FPS sheet), Real-time Video Preview Canvas (play/pause, timestamps, fullscreen, gesture bounding boxes), and Center-Playhead Multi-Track Timeline (pinch-to-zoom, horizontal thumbnail filmstrips, left/right trim handles, split, text overlay track `T`, and audio waveform track).
   - **5 Core Editing Tool Sub-Panels:**
     - **Canvas:** `Free`, `1:1`, `4:5`, `16:9`, `3:4`, `9:16`, rule-of-thirds grid, Crop vs. Fit modes.
     - **Filters:** Horizontal `.cube` 3D LUT strip + intensity slider (`0–100%`).
     - **Speed:** Standard presets (`0.25x`–`4x`) + interactive Bezier Speed Curve editor with draggable keyframes and presets (*Montage*, *Hero*, *Bullet*).
     - **Text:** Bundled offline font styles (*Origin*, *LAST SHOT*, *Bebas Neue*, *Oswald*, *Poppins*, *Playfair*, *Lobster*, *Raleway*), alignment, size/letter-spacing/line-height sliders, and color/stroke/shadow/opacity controls.
     - **Audio:** Bundled offline Music (*Mood*, *Harmony*, *Travel*) and SFX tabs with waveform preview and volume/fade controls.

2. **Create `ARCHITECTURE_CONTRACT.md` in the workspace root:**
   - Define the exact Gradle multi-module dependency graph (`:core:domain`, `:core:designsystem`, `:core:database`, `:core:media-engine`, `:feature:projects`, `:feature:editor`, `:preview-catalog`, `:composeApp`).
   - Specify strict module dependency rules (e.g., `:feature:editor` cannot depend on `:feature:projects`; `:core:domain` is pure Kotlin with zero Compose/Android/iOS imports).
   - Define exact Kotlin signatures for all `Port` interfaces (`VideoPlayerPort`, `VideoExporterPort`, `FrameExtractorPort`, `MediaPickerPort`).
   - Document the bundled offline asset layout (`composeResources/font/`, `composeResources/files/luts/`, `composeResources/files/audio/`).

3. **Create `PROJECT_STATE.md` in the workspace root:**
   - Create an orchestration status board with checklists for Phases 1–6, Gradle verification gates, and Architectural Decision Records (ADRs).

4. **Completion Gate:**
   - Mark Phase 1 complete in `PROJECT_STATE.md` and summarize readiness for `/phase-2-domain`.
