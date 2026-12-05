---
description: Phase 2 - Scaffold Gradle modules and implement pure Kotlin :core:domain with Undo/Redo and tests
---

# PHASE 2: GRADLE SCAFFOLDING, DOMAIN ENGINE & UNDO/REDO CORE

Read `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` first, produce an Implementation Plan Artifact, and execute Phase 2.

## EXECUTION STEPS
1. **Configure Gradle & Multi-Module Structure:**
   - Set up `gradle/libs.versions.toml` and `settings.gradle.kts` for `:core:domain`, `:core:designsystem`, `:core:database`, `:core:media-engine`, `:feature:projects`, `:feature:editor`, `:preview-catalog`, and `:composeApp`.
   - Use Kotlin 2.1+, Compose Multiplatform 1.7+, Koin 4, Room KMP, Coroutines/Flow, Kotlinx Serialization, and Lucide Compose Icons.

2. **Implement `:core:domain` (Pure Kotlin — Zero Compose or Platform Imports):**
   - **Immutable `@Serializable` Domain Models:** `VideoProject`, `VideoClip`, `SpeedPoint`, `TextLayer`, `AudioClip`, `AspectRatio`, `LutFilter`, and sealed `EditorTool` (`Canvas`, `Filter`, `Speed`, `Text`, `Audio`).
   - **Reactive Undo/Redo Engine (`ProjectHistoryStore`):** Exposes `StateFlow<EditorSnapshot>` backed by a bounded 30-step `ArrayDeque` command stack with `commit()`, `undo()`, and `redo()`.
   - **Single-Responsibility UseCases:**
     - `SplitVideoClipUseCase` (splits clip accurately at playhead timestamp while preserving speed curves and LUTs).
     - `TrimVideoClipUseCase` (clamps minimum clip duration to `200ms` and updates downstream clip offsets).
     - `EvaluateSpeedCurveUseCase` (interpolates speed multipliers across normalized clip time `0.0f..1.0f` and computes effective duration).
     - `UpdateTextLayerUseCase` and `ReorderClipsUseCase`.

3. **Write Comprehensive Unit Tests (`:core:domain/src/commonTest`):**
   - Test Undo/Redo history bounds and state restoration.
   - Test clip splitting math, trim clamping edge cases, and speed curve duration evaluation.

4. **Verification Gate:**
   - Run `./gradlew :core:domain:allTests` and ensure exit code `0`.
   - Update `PROJECT_STATE.md` with completed Phase 2 items and exposed domain APIs.
