---
description: Phase 3 - Build reusable dark UI kit (:core:designsystem) and isolated :preview-catalog
---

# PHASE 3: ATOMIC DESIGN SYSTEM & ISOLATED PREVIEW CATALOG

Read `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` first, produce an Implementation Plan Artifact, and execute Phase 3.

## EXECUTION STEPS
1. **Implement `:core:designsystem`:**
   - **Design Tokens:**
     - `VakEditColors`: `#0D0D0F` primary background, `#1A1A1F` elevated surface, `#26262E` subtle border, `#6C63FF` primary accent purple, `#FF4D6A` destructive red.
     - `VakEditTypography`: Wired to bundled offline fonts in `composeResources/font/` (*Poppins*, *Bebas Neue*, *Oswald*, *Playfair Display*, *Lobster*, *Raleway*).
     - `VakEditSpacing`: Consistent 4dp grid tokens.
   - **Reusable Atomic Components:**
     - `VakEditPillButton` (primary, secondary, destructive variants).
     - `VakEditLabeledSlider` (custom sleek track, live numeric readout, double-tap to reset to default value).
     - `VakEditToolItem` & `VakEditSubPanelHeader` (consistent `X` cancel and `✓` commit header shared across Canvas, Filter, Speed, Text, and Audio panels).
     - `VakEditConfirmDialog` (blurred backdrop modal matching the *"Are you sure?"* exit screen).
     - `VakEditSafeAreaOverlay` (toggleable YouTube Shorts / Instagram Reels UI safe-zone guides).

2. **Implement `:preview-catalog` (Completely Separate Preview Module):**
   - Create `FakeVideoPlayerPort`, `FakeFrameExtractorPort`, `FakeMediaPickerPort`, and rich mock `VideoProject` fixtures.
   - Create dedicated `@Preview` files (`DesignSystemPreview.kt`, `DialogsAndSlidersPreview.kt`) showcasing every atomic component in isolation.
   - Build an interactive `PreviewCatalogScreen` composable so all components can also be browsed on a live device/emulator without loading real videos.

3. **Verification Gate:**
   - Run `./gradlew :core:designsystem:assembleDebug :preview-catalog:assembleDebug` and ensure zero compiler warnings.
   - Update `PROJECT_STATE.md` with completed Phase 3 items.
