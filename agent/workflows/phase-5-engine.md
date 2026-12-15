---
description: Phase 5 - Implement Room KMP database and expect/actual Media3 + AVFoundation video engines
---

# PHASE 5: HARDWARE VIDEO ENGINE (MEDIA3 + AVFOUNDATION) & ROOM PERSISTENCE

Read `ARCHITECTURE_CONTRACT.md` and `PROJECT_STATE.md` first, produce an Implementation Plan Artifact, and execute Phase 5.

## EXECUTION STEPS
1. **Offline Database (`:core:database`):**
   - Configure Room KMP with the bundled SQLite driver (`ProjectEntity`, `ProjectDao`, `ProjectRepositoryImpl`) to auto-save serialized `VideoProject` snapshots locally.
   - Include a `FirstLaunchSeeder` that loads an offline demo project (*LIGHTHOUSE*) on first launch if no drafts exist.

2. **Android Video Engine (`:core:media-engine/src/androidMain` via Jetpack Media3):**
   - `AndroidVideoPlayer`: `ExoPlayer` inside `AndroidView`, syncing playhead position via `Flow<Long>`, applying real-time `.cube` 3D LUT `RgbMatrix`/`LutEffect` shaders, aspect ratio crop/scale transforms, and variable playback speed curves.
   - `AndroidFrameExtractor`: `MediaMetadataRetriever` with an LRU memory/disk bitmap cache for instant timeline filmstrip thumbnails.
   - `AndroidVideoExporter`: Media3 `Transformer` composing multi-clip sequences, speed ramps, `.cube` LUT effects, Compose/Canvas bitmap text overlays, and mixed audio tracks into an H.264/AAC `.mp4` saved to `MediaStore` (`Movies/VakEdit`), emitting `Flow<ExportProgress>`.
   - `AndroidMediaPicker`: Offline `ContentResolver` query returning local videos/images grouped by Recents and Albums.

3. **iOS Video Engine (`:core:media-engine/src/iosMain` via AVFoundation & CoreImage):**
   - `IosVideoPlayer`: `AVPlayer` inside `UIKitView`, applying `AVMutableVideoComposition` with `CIFilter.colorCubeWithColorSpace()` parsed from bundled `.cube` files.
   - `IosFrameExtractor`: `AVAssetImageGenerator` with local disk cache.
   - `IosVideoExporter`: `AVAssetExportSession` rendering video, LUTs, `CALayer` text overlays, and `AVMutableAudioMix` to the iOS Photo Library.
   - `IosMediaPicker`: Offline `PHAsset` local gallery query.

4. **Verification Gate:**
   - Run `./gradlew :core:database:assembleDebug :core:media-engine:assembleDebug` and ensure exit code `0`.
   - Update `PROJECT_STATE.md` with completed Phase 5 items.
