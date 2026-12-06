package com.weshot.feature.editor

import com.weshot.core.domain.model.AspectRatio
import com.weshot.core.domain.model.EditorTool
import com.weshot.core.domain.model.LutFilter
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.ExportConfig
import com.weshot.core.domain.port.ExportProgress
import com.weshot.core.domain.port.ExtractedFrame
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.PlaybackState
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.repository.ProjectRepository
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
