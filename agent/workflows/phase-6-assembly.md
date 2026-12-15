---
description: Phase 6 - Wire full screens, Koin DI, navigation, and run final senior architecture audit
---

# PHASE 6: FULL SCREEN ASSEMBLY, KOIN DI WIRING & END-TO-END AUDIT

Read `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` first, produce an Implementation Plan Artifact, and execute Phase 6.

## EXECUTION STEPS
1. **Assemble `:feature:projects`:**
   - `ProjectsDashboardScreen`: Saved draft cards with thumbnail, title, date, `...` context menu (Rename, Duplicate, Delete), and `+` FAB.
   - `MediaPickerScreen`: Recents/Albums tabs, multi-select numbered order badges (`1, 2, 3...`), duration overlays, and sticky `Create` pill button.

2. **Assemble `:feature:editor`:**
   - Implement `EditorViewModel` managing `ProjectHistoryStore`, active `EditorTool`, playback `StateFlow`, and debounced auto-save to Room KMP.
   - Wire all 5 bottom tool sub-panels (`CanvasPanel`, `FilterPanel`, `SpeedPanel`, `TextPanel`, `AudioPanel`) and the `ExportSheet` (`720p`/`1080p`/`4K`, `24`/`30`/`60fps` + live progress bar).
   - Wire `VakEditConfirmDialog` when exiting the editor with unsaved changes.

3. **Wire `:composeApp` & Koin Dependency Injection:**
   - Configure Koin modules (`domainModule`, `databaseModule`, `mediaEngineModule`, `projectsModule`, `editorModule`) and clean type-safe navigation between `ProjectsDashboard`, `MediaPicker`, `EditorScreen`, and debug `PreviewCatalogScreen`.

4. **Final Senior Architecture & Security Audit:**
   - Verify zero `INTERNET` or network permissions in `AndroidManifest.xml` and `Info.plist`.
   - Verify proper lifecycle cleanup (`DisposableEffect` / `onCleared`) for `ExoPlayer`, `AVPlayer`, and cached `Bitmap`/`UIImage` pools.
   - Run `./gradlew check assembleDebug` and verify exit code `0`.
   - Update `PROJECT_STATE.md` to mark the project production-ready.
