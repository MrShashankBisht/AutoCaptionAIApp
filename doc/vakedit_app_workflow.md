# VakEdit App — End-to-End Code Workflow & Data Flow

This document traces every layer of VakEdit from process startup to video export, matching the exact files, classes, functions, and data models in the repository.

---

## 1. High-Level Architecture & Data Flow

```mermaid
flowchart TD
    subgraph Entry["1. Platform Entry & Koin DI"]
        A1["Android: VakEditApplication.onCreate"] -->|"initVakEditKoin()"| K["AppKoinModules.vakeditModules"]
        A2["Android: MainActivity.onCreate"] -->|"setContent()"| Nav["VakEditApp (VakEditNavHost)"]
        I1["iOS: MainViewController"] -->|"initVakEditKoin()"| K
        I2["iOS: MainViewController"] -->|"ComposeUIViewController"| Nav
        K -->|"binds"| Ports["Domain, Database, MediaEngine, ViewModels"]
    end

    subgraph Dashboard["2. Projects Dashboard (Start Destination)"]
        Nav -->|"ProjectsDashboardRoute"| PD["ProjectsDashboardScreen"]
        PD -->|"koinViewModel()"| PVM["ProjectsViewModel"]
        PVM -->|"seedDemoProjectIfEmpty() + observeAllProjects()"| Repo["ProjectRepositoryImpl"]
        Repo -->|"ProjectDao + ProjectMapper"| DB[("VakEditDatabase (Room SQLite)")]
        PVM -->|"extractFrame()"| FE["FrameExtractorPort (AndroidFrameExtractor)"]
        DB -->|"Flow of List of VideoProject"| PVM
        PVM -->|"StateFlow of ProjectsUiState"| PD
    end

    subgraph Picker["3. Create Project Flow (+ Button)"]
        PD -->|"Tap + icon"| NavPicker["Navigate to MediaPickerRoute"]
        NavPicker --> MP["MediaPickerScreen"]
        MP -->|"koinViewModel()"| MPVM["MediaPickerViewModel"]
        MPVM -->|"hasMediaPermission()"| MPP["MediaPickerPort (AndroidMediaPicker)"]
        MP -->|"Grant Permission"| MPP
        MPP -->|"ContentResolver + MediaStore Flows"| MPVM
        MPVM -->|"extractFrame()"| FE
        MP -->|"Tap Create (N)"| MPVM
        MPVM -->|"build VideoProject + saveProject()"| Repo
        MPVM -->|"onProjectCreated(projectId)"| NavEditor["Navigate to EditorRoute(projectId)"]
    end

    subgraph Editor["4. Editor, History & Offline Export"]
        NavEditor --> ES["EditorScreen"]
        ES -->|"koinViewModel(projectId)"| EVM["EditorViewModel"]
        EVM -->|"getProjectById(projectId)"| Repo
        EVM -->|"loadProject / updateLiveParameters"| VP["VideoPlayerPort (AndroidVideoPlayer / ExoPlayer)"]
        EVM -->|"preview() / commit() / undo() / redo()"| Hist["ProjectHistoryStore"]
        EVM -->|"800ms debounced saveProject()"| Repo
        ES -->|"Tap Export -> Start"| EVM
        EVM -->|"exportProject(project, config)"| EXP["VideoExporterPort (AndroidVideoExporter / Transformer)"]
        EXP -->|"Flow of ExportProgress"| EVM
    end
```

---

## 2. Step-by-Step Sequence Flows

### Phase A: App Launch -> DI Setup -> Projects Dashboard

```mermaid
sequenceDiagram
    participant OS as Android / iOS OS
    participant App as VakEditApplication / MainViewController
    participant Koin as AppKoinModules
    participant Nav as VakEditNavHost
    participant Screen as ProjectsDashboardScreen
    participant VM as ProjectsViewModel
    participant Repo as ProjectRepositoryImpl
    participant Seeder as FirstLaunchSeeder
    participant DAO as ProjectDao (Room)
    participant Frame as AndroidFrameExtractor

    OS->>App: Launch app process
    App->>Koin: initVakEditKoin() (guarded by koinInitialized)
    Koin-->>App: Registers domainModule, bundledAssetsModule, databaseModule, mediaEngineModule, projectsModule, editorModule
    App->>Nav: Render VakEditApp()
    Nav->>Screen: Start at ProjectsDashboardRoute
    Screen->>VM: koinViewModel() creates ProjectsViewModel
    VM->>VM: init -> seedAndObserveProjects()
    VM->>Repo: seedDemoProjectIfEmpty()
    Repo->>DAO: count()
    alt count == 0 (first launch)
        Repo->>Seeder: createDemoProject() ("LIGHTHOUSE")
        Repo->>DAO: upsert(ProjectEntity)
    end
    VM->>Repo: observeAllProjects()
    DAO-->>Repo: Flow of ProjectEntity rows
    Repo-->>VM: Flow of VideoProject (via ProjectMapper.toDomain)
    VM->>VM: Map to ProjectCardUiModel + update ProjectsUiState
    VM->>Frame: extractFrame(firstClip.sourceUri, 400ms)
    Frame-->>VM: ByteArray thumbnail -> ProjectsUiState.thumbnails
    VM-->>Screen: Recompose project cards & covers
```

**Code-by-code trace:**
1. **DI Initialization**:
   - On Android, [VakEditApplication.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/androidMain/kotlin/com/vakedit/app/VakEditApplication.kt#L7-L14) calls `initVakEditKoin { androidContext(this@VakEditApplication) }`.
   - On iOS, [MainViewController.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/iosMain/kotlin/com/vakedit/app/MainViewController.kt#L8-L13) calls `initVakEditKoin()`.
   - [AppKoinModules.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/commonMain/kotlin/com/vakedit/app/di/AppKoinModules.kt#L64-L82) loads 6 modules: `domainModule`, `bundledAssetsModule`, `databaseModule`, `mediaEngineModule`, `projectsModule`, `editorModule`.
2. **Root UI & Navigation**:
   - [MainActivity.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/androidMain/kotlin/com/vakedit/app/MainActivity.kt#L12-L23) sets edge-to-edge dark system bars and renders `VakEditApp(isDebugBuild)`.
   - [VakEditNavHost.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/commonMain/kotlin/com/vakedit/app/navigation/VakEditNavHost.kt#L36-L94) creates a `NavHost` starting at `ProjectsDashboardRoute`.
3. **Dashboard Data Load**:
   - [ProjectsDashboardScreen.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/ProjectsDashboardScreen.kt#L76-L84) injects [ProjectsViewModel](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/ProjectsViewModel.kt#L40-L82) via `koinViewModel()`.
   - `ProjectsViewModel.init` launches `seedAndObserveProjects()`:
     1. Calls `projectRepository.seedDemoProjectIfEmpty()` in [ProjectRepositoryImpl.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/database/src/commonMain/kotlin/com/vakedit/core/database/repository/ProjectRepositoryImpl.kt#L69-L75), which checks `projectDao.count() == 0` under `seedMutex` and inserts [FirstLaunchSeeder.createDemoProject()](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/database/src/commonMain/kotlin/com/vakedit/core/database/seed/FirstLaunchSeeder.kt#L22-L82) (`demo_lighthouse`).
     2. Collects `projectRepository.observeAllProjects()`, which maps [ProjectDao.observeAll()](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/database/src/commonMain/kotlin/com/vakedit/core/database/dao/ProjectDao.kt#L14-L15) SQLite rows through [ProjectMapper.toDomain()](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/database/src/commonMain/kotlin/com/vakedit/core/database/mapper/ProjectMapper.kt#L26-L27).
     3. Converts each `VideoProject` into `ProjectCardUiModel` (computing duration with `EvaluateSpeedCurveUseCase.totalProjectDurationMs`) and calls `extractMissingCovers(projects)` to populate `thumbnails` via [AndroidFrameExtractor.extractFrame()](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/media-engine/src/androidMain/kotlin/com/vakedit/core/mediaengine/frame/AndroidFrameExtractor.kt#L36-L63) (memory `LruCache` -> disk `vakedit_frames` -> `MediaMetadataRetriever`).

---

### Phase B: Clicking `+` -> Media Picker -> Creating a New Project

```mermaid
sequenceDiagram
    participant User
    participant PD as ProjectsDashboardScreen
    participant Nav as VakEditNavHost
    participant MP as MediaPickerScreen
    participant VM as MediaPickerViewModel
    participant Picker as AndroidMediaPicker
    participant Frame as AndroidFrameExtractor
    participant Repo as ProjectRepositoryImpl

    User->>PD: Tap + ("New Project")
    PD->>Nav: onCreateNewProject() -> navigate(MediaPickerRoute)
    Nav->>MP: Compose MediaPickerScreen
    MP->>VM: koinViewModel() creates MediaPickerViewModel
    VM->>VM: init -> refreshPermissionAndLoad()
    VM->>Picker: hasMediaPermission()
    alt Permission not granted
        MP-->>User: Show permission prompt UI
        User->>MP: Grant READ_MEDIA_VIDEO / IMAGES
        MP->>VM: onPermissionResult(true)
    end
    VM->>Picker: observeAlbums() + observeMedia(selectedAlbumId)
    Picker-->>VM: MediaStore Video/Images snapshots (IO thread)
    VM->>Frame: extractGridThumbnails() (first 60 items, 240x240)
    Frame-->>VM: ByteArray thumbnails -> MediaPickerUiState.thumbnails
    User->>MP: Tap media tiles (ordered multi-select 1, 2, 3...)
    MP->>VM: toggleSelection(item.id)
    User->>MP: Tap "Create (N)" CTA
    MP->>VM: createProjectFromSelection(onProjectCreated)
    VM->>VM: Build VideoClip list + recalculateTimelineOffsets() + inferAspectRatio()
    VM->>Repo: saveProject(VideoProject)
    VM-->>Nav: onProjectCreated(projectId)
    Nav->>Nav: navigate(EditorRoute(projectId)) with popUpTo(MediaPickerRoute, inclusive=true)
```

**Code-by-code trace:**
1. **Navigation Trigger**:
   - In [ProjectsDashboardScreen.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/ProjectsDashboardScreen.kt#L299-L309) (top bar `+`) or the bottom floating dock, tapping `+` invokes `onCreateNewProject()`, which calls `navController.navigate(MediaPickerRoute)` in [VakEditNavHost.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/commonMain/kotlin/com/vakedit/app/navigation/VakEditNavHost.kt#L54-L56).
2. **Permission & Gallery Observation**:
   - [MediaPickerScreen.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/MediaPickerScreen.kt#L70-L79) obtains [MediaPickerViewModel](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/MediaPickerViewModel.kt#L54-L90) via Koin (`projectsModule`).
   - `init` calls `refreshPermissionAndLoad()`, checking `mediaPicker.hasMediaPermission()`.
   - When granted (or after `rememberMediaPermissionRequester` returns `true` to `onPermissionResult(true)`), `observeAlbums()` and `observeMedia(selectedAlbumId)` register `ContentObserver`s in [AndroidMediaPicker.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/media-engine/src/androidMain/kotlin/com/vakedit/core/mediaengine/picker/AndroidMediaPicker.kt#L48-L100) and emit `LocalMediaAlbum` and `LocalMediaItem` lists on `Dispatchers.IO`.
   - `extractGridThumbnails(items)` fetches `240x240` thumbnails for up to 60 items via `FrameExtractorPort`.
3. **Selection & Project Creation**:
   - Tapping a tile calls `viewModel.toggleSelection(item.id)`, preserving tap order in `selectedItemIds` so numbered badges (`1, 2, 3...`) render.
   - Tapping `Create (N)` (or `Use Bundled Demo Clip` if empty) invokes `createProjectFromSelection` / `createProjectWithBundledDemoClip` in [MediaPickerViewModel.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/projects/src/commonMain/kotlin/com/vakedit/feature/projects/MediaPickerViewModel.kt#L124-L212).
   - It creates `VideoClip` objects, runs `evaluateSpeedCurve.recalculateTimelineOffsets(rawClips)`, infers `AspectRatio` from the first item's dimensions, saves the `VideoProject` to Room via `projectRepository.saveProject(project)`, and invokes `onProjectCreated(project.id)`, navigating straight to `EditorRoute(projectId)` while popping `MediaPickerRoute` off the back stack.

---

### Phase C: Editor Workspace, Undo/Redo, Live Playback & Auto-Save

```mermaid
sequenceDiagram
    participant Nav as VakEditNavHost
    participant ES as EditorScreen
    participant EVM as EditorViewModel
    participant Repo as ProjectRepositoryImpl
    participant Hist as ProjectHistoryStore
    participant Player as AndroidVideoPlayer (ExoPlayer)

    Nav->>ES: Compose EditorScreen(projectId)
    ES->>EVM: koinViewModel(key=projectId) { parametersOf(projectId) }
    EVM->>Repo: getProjectById(projectId)
    Repo-->>EVM: VideoProject
    EVM->>EVM: recalculateTimelineOffsets() + store entryBaselineProject
    EVM->>Hist: ProjectHistoryStore(initialProject)
    EVM->>Player: videoPlayer.loadProject(normalized)
    Player-->>EVM: StateFlow of PlaybackState (positionMs, isPlaying, durationMs)

    Note over ES,Player: Interactive Drag / Slider (e.g. Trim, LUT Intensity, Speed, Text)
    ES->>EVM: previewTrimClip / previewLutIntensity / previewTextTransform
    EVM->>Hist: store.preview(previewProject) (no undo entry yet)
    EVM->>Player: videoPlayer.updateLiveParameters(previewProject)

    Note over ES,Repo: Commit Action (e.g. Split, Filter Select, Release Slider, Undo/Redo)
    ES->>EVM: commitTrimClip / splitSelectedOrPlayheadClip / undo / redo
    EVM->>Hist: store.commit(newProject) (ArrayDeque max 30 steps)
    EVM->>Player: videoPlayer.updateLiveParameters(project)
    EVM->>EVM: scheduleDebouncedSave(800ms)
    EVM->>Repo: projectRepository.saveProject(project)
```

**Code-by-code trace:**
1. **Initialization**:
   - [EditorScreen.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/editor/src/commonMain/kotlin/com/vakedit/feature/editor/EditorScreen.kt#L95-L105) passes `projectId` to `koinViewModel` -> `editorModule` in [AppKoinModules.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/composeApp/src/commonMain/kotlin/com/vakedit/app/di/AppKoinModules.kt#L47-L61).
   - [EditorViewModel.loadInitialProject()](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/editor/src/commonMain/kotlin/com/vakedit/feature/editor/EditorViewModel.kt#L118-L154) loads the `VideoProject` from `ProjectRepository`, recalculates clip timeline offsets, saves `entryBaselineProject` (used if the user chooses Discard & Exit), initializes [ProjectHistoryStore](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/domain/src/commonMain/kotlin/com/vakedit/core/domain/history/ProjectHistoryStore.kt#L26), updates `EditorUiState`, and calls `videoPlayer.loadProject(normalized)`.
2. **Two-Phase Preview vs. Commit Pipeline**:
   - **Live Previews** (`previewTrimClip`, `previewClipTransition`, `previewLutIntensity`, `previewSpeedCurve`, `previewTextTransform`, `previewStickerTiming`, `previewAudioVolume`): call `store.preview(...)` and `videoPlayer.updateLiveParameters(...)` without flooding the 30-step undo stack or writing to SQLite on every drag frame.
   - **Multi-Layer Timeline & Cut Transitions**: `TimelineCanvas` renders all 5 layers (`Text`, `Sticker`, `Overlay`, `Video`, `Audio`) with left `+` header badges and trailing `+` asset tiles, plus elevated between-clip `[+]` cut buttons (`openTransitionForCut`) backed by `Base`, `Matte`, and `Effect` transition categories (12 per category, 36 total).
   - **Commits** (`splitSelectedOrPlayheadClip` resetting interior cut transition to `NONE`, `commitTrimClip`, `applyTransitionToAllCuts`, `commitSubPanel`, `selectLutFilter`, `commitSpeedCurve`, `addBundledAudio`, etc.): call `commitAndSync(...)`, which pushes to `ProjectHistoryStore.commit(...)`, syncs `AndroidVideoPlayer` / `AndroidPreviewEngine` (updating dual-decoder A→B transitions, `.cube` 3D LUT effects, speed curves, and crossfaded companion audio), and starts an `800ms` debounced `autoSaveJob` to `projectRepository.saveProject(project)`.
   - **Sub-Panel Cancel / Save**: Opening a tool panel or tapping a between-clip `[+]` captures `subPanelEntryProject`; `cancelSubPanel()` reverts to it, while `commitSubPanel()`, `applyTransitionToAllCuts()`, and `saveAndConfirmChanges()` flush the save immediately.

---

### Phase D: Offline Export Pipeline

1. Tapping Export in `EditorScreen` calls `EditorViewModel.openExportSheet()` ([EditorViewModel.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/editor/src/commonMain/kotlin/com/vakedit/feature/editor/EditorViewModel.kt#L729-L737)), pausing playback and resetting `exportProgress` to `ExportProgress.Idle`.
2. Selecting resolution/FPS (`selectExportResolution`, `selectExportFps`) and tapping Export calls `startExport()` ([EditorViewModel.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/editor/src/commonMain/kotlin/com/vakedit/feature/editor/EditorViewModel.kt#L761-L785)):
   - Flushes any pending project save (`flushSave(project, markConfirmed = true)`).
   - Builds `ExportConfig(resolution, fps, outputFileName)`.
   - Collects `videoExporter.exportProject(project, config)` from [AndroidVideoExporter.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/core/media-engine/src/androidMain/kotlin/com/vakedit/core/mediaengine/export/AndroidVideoExporter.kt#L58), which composes Media3 `Transformer` (`EditedMediaItemSequence`, `SpeedChangeEffect`, `.cube` 3D LUT effects, rasterized `OverlayEffect` text layers, and mixed `AudioClip`s), writes to `Movies/VakEdit`, and streams `ExportProgress` (`Preparing` -> `Rendering` -> `Completed` / `Failed` / `Cancelled`) back to `EditorUiState`.
3. Leaving `EditorScreen` triggers `EditorViewModel.onCleared()` ([EditorViewModel.kt](file:///Users/shashank/Antigravity/AutoCaptionAIApp/feature/editor/src/commonMain/kotlin/com/vakedit/feature/editor/EditorViewModel.kt#L800-L806)), cancelling jobs/exports and calling `videoPlayer.release()`.
