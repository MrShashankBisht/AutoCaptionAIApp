package com.weshot.feature.editor

import com.weshot.core.domain.model.AspectRatio
import com.weshot.core.domain.model.EditorTool
import com.weshot.core.domain.model.KeyframeAnimationPreset
import com.weshot.core.domain.model.KeyframeTargetType
import com.weshot.core.domain.model.LutFilter
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.ExportConfig
import com.weshot.core.domain.port.ExportProgress
import com.weshot.core.domain.port.ExtractedFrame
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.LocalAudioItem
import com.weshot.core.domain.port.LocalMediaItem
import com.weshot.core.domain.port.MediaType
import com.weshot.core.domain.port.PlaybackState
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.feature.editor.model.BundledAudioCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun editorViewModel_mutatesHistoryUndoRedoAutoSaveAndExitConfirm() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val exporter = FakeExporterPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = exporter,
            frameExtractor = FakeExtractorPort(),
            nowEpochMs = { 2_000L }
        )
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isLoading)
        assertEquals("LIGHTHOUSE", vm.uiState.value.project?.title)
        assertTrue(player.loaded)

        // Open Canvas & change aspect ratio -> verify history + dirty + debounced save
        vm.openTool(EditorTool.Canvas)
        vm.updateAspectRatio(AspectRatio.RATIO_4_5)
        vm.commitSubPanel()

        assertEquals(AspectRatio.RATIO_4_5, vm.uiState.value.project?.aspectRatio)
        assertTrue(vm.uiState.value.snapshot?.canUndo == true)
        assertTrue(vm.uiState.value.hasUnconfirmedChanges)

        // Debounced save triggers after 800ms
        advanceTimeBy(900L)
        advanceUntilIdle()
        assertEquals(AspectRatio.RATIO_4_5, repo.stored?.aspectRatio)

        // Undo restores 9:16
        vm.undo()
        assertEquals(AspectRatio.RATIO_9_16, vm.uiState.value.project?.aspectRatio)
        assertTrue(vm.uiState.value.snapshot?.canRedo == true)

        // Redo restores 4:5
        vm.redo()
        assertEquals(AspectRatio.RATIO_4_5, vm.uiState.value.project?.aspectRatio)

        // Exit request shows confirmation dialog when unconfirmed changes exist
        var exited = false
        vm.requestExit { exited = true }
        assertFalse(exited)
        assertTrue(vm.uiState.value.showExitConfirmDialog)

        // Confirm discard restores baseline and exits
        vm.confirmDiscardAndExit { exited = true }
        advanceUntilIdle()
        assertTrue(exited)
        assertEquals(AspectRatio.RATIO_9_16, repo.stored?.aspectRatio)
    }

    @Test
    fun editorViewModel_exportAndReleaseWorkCleanly() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val exporter = FakeExporterPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = exporter,
            frameExtractor = FakeExtractorPort(),
            nowEpochMs = { 5_000L }
        )
        advanceUntilIdle()

        vm.selectLutFilter(LutFilter.CINEMATIC)
        vm.openExportSheet()
        vm.startExport()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.exportProgress is ExportProgress.Completed)
        assertFalse(vm.uiState.value.hasUnconfirmedChanges)
    }

    @Test
    fun editorViewModel_supportsMultipleVideoOverlaysMultipleAudioAndKeyframes() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val exporter = FakeExporterPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = exporter,
            frameExtractor = FakeExtractorPort(),
            nowEpochMs = { 10_000L }
        )
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isBlockingBusy)

        // 1. Add two video overlays and edit their audio & settings separately
        vm.addVideoOverlayFromMedia(
            LocalMediaItem(
                id = "m1",
                uri = "overlay1.mp4",
                type = MediaType.VIDEO,
                durationMs = 5_000L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1L,
                albumId = "a1",
                albumName = "Camera"
            )
        )
        advanceUntilIdle()
        val ov1Id = vm.uiState.value.selectedOverlayId!!

        vm.addVideoOverlayFromMedia(
            LocalMediaItem(
                id = "m2",
                uri = "overlay2.mp4",
                type = MediaType.VIDEO,
                durationMs = 6_000L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 2L,
                albumId = "a1",
                albumName = "Camera"
            )
        )
        advanceUntilIdle()
        val ov2Id = vm.uiState.value.selectedOverlayId!!

        vm.selectOverlay(ov1Id)
        vm.commitSelectedOverlayProperties { it.copy(volume = 0.2f, scale = 0.75f, isMuted = true) }
        vm.selectOverlay(ov2Id)
        vm.commitSelectedOverlayProperties { it.copy(volume = 0.9f, opacity = 0.6f, isMuted = false) }
        advanceUntilIdle()

        val overlays = vm.uiState.value.project!!.videoOverlays
        assertEquals(2, overlays.size)
        assertEquals(0.2f, overlays[0].volume)
        assertTrue(overlays[0].isMuted)
        assertEquals(0.75f, overlays[0].scale)
        assertEquals(0.9f, overlays[1].volume)
        assertFalse(overlays[1].isMuted)
        assertEquals(0.6f, overlays[1].opacity)

        // 2. Add multiple audio files (bundled + device) and edit each separately
        vm.addBundledAudio(BundledAudioCatalog.MusicTracks.first())
        advanceUntilIdle()
        val audio1Id = vm.uiState.value.selectedAudioClipId!!

        vm.addDeviceAudioItem(
            LocalAudioItem(
                id = "dev_a1",
                uri = "content://media/external/audio/1",
                title = "Voiceover",
                artist = "Mic",
                durationMs = 4_000L
            )
        )
        advanceUntilIdle()
        val audio2Id = vm.uiState.value.selectedAudioClipId!!

        vm.commitAudioProperties(audio1Id) { it.copy(volume = 0.35f, isMuted = true) }
        vm.commitAudioProperties(audio2Id) { it.copy(volume = 0.95f, fadeInMs = 1_000L) }
        advanceUntilIdle()

        val audios = vm.uiState.value.project!!.audioClips
        assertEquals(2, audios.size)
        assertEquals(0.35f, audios[0].volume)
        assertTrue(audios[0].isMuted)
        assertEquals(0.95f, audios[1].volume)
        assertEquals(1_000L, audios[1].fadeInMs)

        // 3. Keyframes on TextLayer (and verify neutral default text)
        vm.addDefaultTextLayer()
        advanceUntilIdle()
        val textLayer = vm.uiState.value.selectedTextLayer!!
        assertEquals("Title", textLayer.text)

        vm.selectKeyframeTarget(KeyframeTargetType.TEXT)
        vm.applyKeyframePreset(KeyframeAnimationPreset.POP_IN)
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.selectedTextLayer!!.keyframes.size)

        vm.seekTo(200L)
        vm.toggleOrUpsertKeyframeAtPlayhead()
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.selectedTextLayer!!.keyframes.size)
    }

    @Test
    fun editorViewModel_movesTracksHorizontallyAndAcrossLanes() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val exporter = FakeExporterPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = exporter,
            frameExtractor = FakeExtractorPort(),
            nowEpochMs = { 12_000L }
        )
        advanceUntilIdle()

        // Duplicate clip and move second clip ahead of first
        vm.duplicateSelectedClip()
        advanceUntilIdle()
        val clipsBefore = vm.uiState.value.project!!.clips
        assertEquals(2, clipsBefore.size)
        val secondId = clipsBefore[1].id
        vm.moveMainClip(fromIndex = 1, toIndex = 0)
        advanceUntilIdle()
        assertEquals(secondId, vm.uiState.value.project!!.clips.first().id)

        // Add two overlays and move the second overlay forward in time and down/up across lanes
        val item = LocalMediaItem(
            id = "m1",
            uri = "overlay.mp4",
            type = MediaType.VIDEO,
            durationMs = 5_000L,
            width = 1080,
            height = 1920,
            dateAddedEpochSec = 1L,
            albumId = "a1",
            albumName = "Camera"
        )
        vm.addVideoOverlayFromMedia(item)
        advanceUntilIdle()
        val ov1Id = vm.uiState.value.selectedOverlayId!!
        vm.addVideoOverlayFromMedia(item.copy(id = "m2"))
        advanceUntilIdle()
        val ov2Id = vm.uiState.value.selectedOverlayId!!

        vm.previewMoveVideoOverlay(ov2Id, newTimelineStartMs = 2_500L, laneDirection = 1)
        vm.commitMoveVideoOverlay()
        advanceUntilIdle()
        val ov2Moved = vm.uiState.value.project!!.videoOverlays.first { it.id == ov2Id }
        assertEquals(2_500L, ov2Moved.timelineStartMs)
        assertEquals(1, ov2Moved.trackLane)

        // Move ov2 up above ov1 and confirm ov1 swaps down to lane 1
        vm.previewMoveVideoOverlay(ov2Id, newTimelineStartMs = 1_500L, laneDirection = -1)
        vm.commitMoveVideoOverlay()
        advanceUntilIdle()
        val ov1AfterSwap = vm.uiState.value.project!!.videoOverlays.first { it.id == ov1Id }
        val ov2Top = vm.uiState.value.project!!.videoOverlays.first { it.id == ov2Id }
        assertEquals(1_500L, ov2Top.timelineStartMs)
        assertEquals(0, ov2Top.trackLane)
        assertEquals(1, ov1AfterSwap.trackLane)
        assertTrue(ov2Top.zIndex > ov1AfterSwap.zIndex)

        // Add two audio tracks and move horizontally + vertically
        vm.addBundledAudio(BundledAudioCatalog.MusicTracks.first())
        advanceUntilIdle()
        vm.addBundledAudio(BundledAudioCatalog.SfxClips.first())
        advanceUntilIdle()
        val audio2Id = vm.uiState.value.selectedAudioClipId!!
        vm.previewMoveAudioClip(audio2Id, newStartMs = 3_000L, laneDirection = 1)
        vm.commitMoveAudioClip()
        advanceUntilIdle()
        val audio2Moved = vm.uiState.value.project!!.audioClips.first { it.id == audio2Id }
        assertEquals(3_000L, audio2Moved.startMs)
        assertEquals(1, audio2Moved.trackLane)

        // Add two text layers and move horizontally + vertically
        vm.addDefaultTextLayer()
        advanceUntilIdle()
        vm.addDefaultTextLayer()
        advanceUntilIdle()
        val text2Id = vm.uiState.value.selectedTextLayerId!!
        vm.previewMoveTextLayer(text2Id, newStartMs = 1_200L, laneDirection = 1)
        vm.commitMoveTextLayer()
        advanceUntilIdle()
        val text2Moved = vm.uiState.value.project!!.textLayers.first { it.id == text2Id }
        assertEquals(1_200L, text2Moved.startMs)
        assertEquals(1, text2Moved.trackLane)
    }

    private class FakeProjectRepository : ProjectRepository {
        var stored: VideoProject? = VideoProject(
            id = "demo_1",
            title = "LIGHTHOUSE",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            aspectRatio = AspectRatio.RATIO_9_16,
            clips = listOf(
                VideoClip(
                    id = "c1",
                    sourceUri = "files/demo/lighthouse_sample.mp4",
                    sourceDurationMs = 10_000L
                )
            )
        )

        override fun observeAllProjects(): Flow<List<VideoProject>> = flowOf(listOfNotNull(stored))
        override suspend fun getProjectById(id: String): VideoProject? = stored?.takeIf { it.id == id }
        override suspend fun saveProject(project: VideoProject) {
            stored = project
        }
        override suspend fun duplicateProject(id: String): VideoProject? = null
        override suspend fun renameProject(id: String, newTitle: String) = Unit
        override suspend fun deleteProject(id: String) = Unit
        override suspend fun seedDemoProjectIfEmpty() = Unit
    }

    private class FakePlayerPort : VideoPlayerPort {
        private val _state = MutableStateFlow(PlaybackState(totalDurationMs = 10_000L))
        override val playbackState: StateFlow<PlaybackState> = _state.asStateFlow()
        var loaded = false
        var released = false

        override suspend fun loadProject(project: VideoProject) {
            loaded = true
        }
        override suspend fun updateLiveParameters(project: VideoProject) = Unit
        override fun play() {
            _state.value = _state.value.copy(isPlaying = true)
        }
        override fun pause() {
            _state.value = _state.value.copy(isPlaying = false)
        }
        override fun seekTo(positionMs: Long) {
            _state.value = _state.value.copy(positionMs = positionMs)
        }
        override fun setMuted(muted: Boolean) = Unit
        override fun release() {
            released = true
        }
    }

    private class FakeExporterPort : VideoExporterPort {
        override fun exportProject(project: VideoProject, config: ExportConfig): Flow<ExportProgress> =
            flowOf(
                ExportProgress.Preparing("Preparing"),
                ExportProgress.Rendering(0.5f),
                ExportProgress.Completed("file:///out.mp4", 10_000L)
            )

        override fun cancelExport() = Unit
    }

    private class FakeExtractorPort : FrameExtractorPort {
        override suspend fun extractFrame(
            sourceUri: String,
            timestampMs: Long,
            targetWidthPx: Int,
            targetHeightPx: Int
        ): Result<ExtractedFrame> = Result.failure(IllegalStateException("unused"))

        override suspend fun extractFilmstrip(
            sourceUri: String,
            startMs: Long,
            endMs: Long,
            frameCount: Int,
            targetWidthPx: Int,
            targetHeightPx: Int
        ): List<ExtractedFrame> = emptyList()

        override fun clearCache() = Unit
    }
}
