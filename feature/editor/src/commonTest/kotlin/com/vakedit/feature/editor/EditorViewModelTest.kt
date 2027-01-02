package com.vakedit.feature.editor

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.CloudTranscriptionJob
import com.vakedit.core.domain.model.EditorTool
import com.vakedit.core.domain.model.KeyframeAnimationPreset
import com.vakedit.core.domain.model.KeyframeTargetType
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.SpeedPoint
import com.vakedit.core.domain.model.StickerKind
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TransitionCategory
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.AutoCaptionPort
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.ExtractedAudioResult
import com.vakedit.core.domain.port.ExtractedFrame
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.LocalAudioItem
import com.vakedit.core.domain.port.LocalMediaItem
import com.vakedit.core.domain.port.LocalMediaReaderPort
import com.vakedit.core.domain.port.MediaType
import com.vakedit.core.domain.port.PlaybackState
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import com.vakedit.feature.editor.model.BundledAudioCatalog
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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

    @Test
    fun editorViewModel_singleSelectionOverlaySpeedVideoVolumeExtractAudioLockAndEngineJson() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val exporter = FakeExporterPort()
        val fakeExtractor = object : AudioExtractorPort {
            override suspend fun extractAudioFromVideo(
                sourceUri: String,
                outputId: String,
                title: String
            ): Result<ExtractedAudioResult> = Result.success(
                ExtractedAudioResult(
                    audioUri = "file:///extracted_$outputId.m4a",
                    durationMs = 10_000L,
                    title = title
                )
            )
        }
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = exporter,
            frameExtractor = FakeExtractorPort(),
            audioExtractor = fakeExtractor,
            nowEpochMs = { 20_000L }
        )
        advanceUntilIdle()

        // 1. Add overlay -> ONLY overlay should be selected (not clip/text/audio simultaneously)
        vm.addVideoOverlayFromMedia(
            LocalMediaItem(
                id = "ov_media",
                uri = "ov.mp4",
                type = MediaType.VIDEO,
                durationMs = 4_000L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1L,
                albumId = "a1",
                albumName = "Camera"
            )
        )
        advanceUntilIdle()
        val ovId = vm.uiState.value.selectedOverlayId
        assertNotNull(ovId)
        assertNull(vm.uiState.value.selectedClipId)
        assertNull(vm.uiState.value.selectedTextLayerId)
        assertNull(vm.uiState.value.selectedAudioClipId)

        // 2. Increasing speed applies ONLY to the selected overlay, NOT base video clip
        vm.applyQuickSpeed(2.0f)
        advanceUntilIdle()
        val ovAfterSpeed = vm.uiState.value.project!!.videoOverlays.first { it.id == ovId }
        val mainClipAfterSpeed = vm.uiState.value.project!!.clips.first()
        assertEquals(2.0f, ovAfterSpeed.speedCurve.first().speedMultiplier)
        assertEquals(1.0f, mainClipAfterSpeed.speedCurve.first().speedMultiplier)

        // 3. Select base video clip, decrease its volume, and extract its audio into parallel track
        vm.selectClip(mainClipAfterSpeed.id)
        assertNull(vm.uiState.value.selectedOverlayId)
        vm.previewClipVolume(mainClipAfterSpeed.id, 0.35f)
        vm.commitClipVolume()
        advanceUntilIdle()
        assertEquals(0.35f, vm.uiState.value.project!!.clips.first().volume)

        vm.extractAudioFromSelectedVideo()
        advanceUntilIdle()
        val projectAfterExtract = vm.uiState.value.project!!
        assertTrue(projectAfterExtract.clips.first().isMuted)
        assertEquals(1, projectAfterExtract.audioClips.size)
        val extractedAudio = projectAfterExtract.audioClips.first()
        assertEquals(AudioCategory.EXTRACTED, extractedAudio.category)
        assertEquals(0L, extractedAudio.startMs)
        assertEquals(10_000L, extractedAudio.endMs)
        assertEquals(extractedAudio.id, vm.uiState.value.selectedAudioClipId)
        assertNull(vm.uiState.value.selectedClipId)

        // 4. Lock selected audio clip -> cannot delete or change volume while locked
        vm.toggleLockSelectedItem()
        assertTrue(vm.uiState.value.isSelectedItemLocked)
        assertFalse(vm.uiState.value.canDeleteSelectedItem)
        vm.deleteSelectedItem()
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.project!!.audioClips.size)

        vm.toggleLockSelectedItem()
        assertFalse(vm.uiState.value.isSelectedItemLocked)

        // 5. Apply engine JSON payload automatically
        val jsonPayload = """
            {
              "captions": [
                {
                  "id": "eng_1",
                  "text": "Synced Caption",
                  "startMs": 100,
                  "endMs": 1800,
                  "style": { "fontId": "bebas_neue", "textColorHex": "#FFDF36" }
                }
              ]
            }
        """.trimIndent()
        val result = vm.applyEngineTimelineJson(jsonPayload)
        advanceUntilIdle()
        assertTrue(result.isSuccess)
        assertTrue(vm.uiState.value.project!!.textLayers.any { it.id == "eng_1" && it.text == "Synced Caption" })
    }

    @Test
    fun `save custom text style and generate multi-layer AI captions from audio`() = runTest {
        val repo = FakeProjectRepository()
        val styleRepo = FakeTextStyleRepository()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = FakePlayerPort(),
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort(),
            audioExtractor = object : AudioExtractorPort {
                override suspend fun extractAudioFromVideo(
                    sourceUri: String,
                    outputId: String,
                    title: String
                ): Result<ExtractedAudioResult> = Result.success(
                    ExtractedAudioResult("file:///extracted.m4a", 4_000L, title)
                )
            },
            textStyleRepository = styleRepo,
            autoCaptionPort = object : AutoCaptionPort {
                override suspend fun generateCaptionsFromAudio(
                    audioBytes: ByteArray,
                    fileName: String,
                    contentType: String,
                    projectId: String?,
                    languageMode: String,
                    captionMode: CloudCaptionMode,
                    stylePreset: String?,
                    textStyleId: String?,
                    onStatusUpdate: (String) -> Unit
                ): Result<CloudTranscriptionJob> {
                    assertTrue(audioBytes.isNotEmpty())
                    return Result.success(
                        CloudTranscriptionJob(
                            id = "job-ai-1",
                            status = "COMPLETED",
                            detectedLanguage = "en",
                            engineTimelineJson = """
                                {
                                  "schemaVersion": 1,
                                  "textLayers": [
                                    {"id":"cap_s_1","text":"Hello world","startMs":0,"endMs":1500,"fontId":"oswald","fontSizeSp":28.0,"trackLane":0,"offsetYNorm":0.8},
                                    {"id":"cap_w_1","text":"Hello","startMs":0,"endMs":700,"fontId":"oswald","fontSizeSp":32.0,"trackLane":1,"offsetYNorm":0.68},
                                    {"id":"cap_h_1","text":"CAPTIONS • EN","startMs":0,"endMs":2500,"fontId":"bebas_neue","fontSizeSp":22.0,"trackLane":2,"offsetYNorm":0.18}
                                  ]
                                }
                            """.trimIndent()
                        )
                    )
                }
            },
            localMediaReader = object : LocalMediaReaderPort {
                override suspend fun readBytes(uri: String): Result<ByteArray> = Result.success("m4a-bytes".encodeToByteArray())
            },
            nowEpochMs = { 9_000L }
        )
        advanceUntilIdle()

        // 1. Add and style a text layer, then save as custom style
        vm.addDefaultTextLayer()
        advanceUntilIdle()
        vm.commitSelectedTextProperties { it.copy(fontId = "lobster", textColorArgb = 0xFFFFDF36L, alignment = TextAlignment.START) }
        vm.saveCurrentLayerAsStyle("My Gold Script")
        advanceUntilIdle()

        val savedStyles = vm.uiState.value.savedTextStyles
        assertEquals(1, savedStyles.size)
        assertEquals("My Gold Script", savedStyles[0].name)
        assertEquals("lobster", savedStyles[0].fontId)

        // 2. Run Auto Caption (AI)
        vm.generateAutoCaptions(captionMode = CloudCaptionMode.MULTI_LAYER, savedStyleId = savedStyles[0].id)
        advanceUntilIdle()

        val layers = vm.uiState.value.project!!.textLayers
        assertTrue(layers.any { it.id == "cap_s_1" && it.trackLane == 0 })
        assertTrue(layers.any { it.id == "cap_w_1" && it.trackLane == 1 })
        assertTrue(layers.any { it.id == "cap_h_1" && it.trackLane == 2 })
    }

    @Test
    fun `transcribe selected audio track aligns captions to audio timeline offset and applies automatically`() = runTest {
        val repo = FakeProjectRepository()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = FakePlayerPort(),
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort(),
            autoCaptionPort = object : AutoCaptionPort {
                override suspend fun generateCaptionsFromAudio(
                    audioBytes: ByteArray,
                    fileName: String,
                    contentType: String,
                    projectId: String?,
                    languageMode: String,
                    captionMode: CloudCaptionMode,
                    stylePreset: String?,
                    textStyleId: String?,
                    onStatusUpdate: (String) -> Unit
                ): Result<CloudTranscriptionJob> {
                    assertEquals("audio.mp3", fileName)
                    assertEquals("audio/mpeg", contentType)
                    return Result.success(
                        CloudTranscriptionJob(
                            id = "job-audio-1",
                            status = "COMPLETED",
                            detectedLanguage = "en",
                            engineTimelineJson = """
                                {
                                  "schemaVersion": 1,
                                  "textLayers": [
                                    {"id":"aud_s_1","text":"Beat drops","startMs":0,"endMs":1200,"fontId":"oswald","fontSizeSp":28.0,"trackLane":0}
                                  ]
                                }
                            """.trimIndent()
                        )
                    )
                }
            },
            localMediaReader = object : LocalMediaReaderPort {
                override suspend fun readBytes(uri: String): Result<ByteArray> = Result.success("mp3-bytes".encodeToByteArray())
            },
            nowEpochMs = { 12_000L }
        )
        advanceUntilIdle()

        vm.seekTo(3_000L)
        vm.addDeviceAudioItem(
            LocalAudioItem(
                id = "dev_1",
                uri = "file:///voiceover.mp3",
                title = "Voiceover",
                artist = "Me",
                durationMs = 4_000L,
                mimeType = "audio/mpeg"
            )
        )
        advanceUntilIdle()

        val audioId = vm.uiState.value.selectedAudioClipId!!
        vm.transcribeAudioClipToText(audioId)
        advanceUntilIdle()

        val appliedLayer = vm.uiState.value.project!!.textLayers.firstOrNull { it.id == "aud_s_1" }
        assertNotNull(appliedLayer)
        assertEquals(3_000L, appliedLayer.startMs)
        assertEquals(4_200L, appliedLayer.endMs)
        assertTrue(vm.uiState.value.activeTool is EditorTool.Text)
    }

    @Test
    fun `reloadProjectFromRepository picks up newly added clips and supports undo`() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort(),
            nowEpochMs = { 12_000L }
        )
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.project!!.clips.size)

        val current = repo.getProjectById("demo_1")!!
        val addedClip = VideoClip(
            id = "clip_added_2",
            sourceUri = "file:///second.mp4",
            sourceDurationMs = 4_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            timelineStartMs = 10_000L
        )
        repo.saveProject(current.copy(clips = current.clips + addedClip, updatedAtEpochMs = 20_000L))

        vm.reloadProjectFromRepository()
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.project!!.clips.size)
        assertEquals("clip_added_2", vm.uiState.value.project!!.clips[1].id)
        assertTrue(vm.uiState.value.snapshot!!.canUndo)

        vm.undo()
        advanceUntilIdle()
        assertEquals(1, vm.uiState.value.project!!.clips.size)
    }

    @Test
    fun `transcribe parallel video overlay and apply multiple parallel video audio and text layers`() = runTest {
        val repo = FakeProjectRepository()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = FakePlayerPort(),
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort(),
            audioExtractor = object : AudioExtractorPort {
                override suspend fun extractAudioFromVideo(
                    sourceUri: String,
                    outputId: String,
                    title: String
                ): Result<ExtractedAudioResult> = Result.success(
                    ExtractedAudioResult("file:///$outputId.m4a", 5_000L, title)
                )
            },
            autoCaptionPort = object : AutoCaptionPort {
                override suspend fun generateCaptionsFromAudio(
                    audioBytes: ByteArray,
                    fileName: String,
                    contentType: String,
                    projectId: String?,
                    languageMode: String,
                    captionMode: CloudCaptionMode,
                    stylePreset: String?,
                    textStyleId: String?,
                    onStatusUpdate: (String) -> Unit
                ): Result<CloudTranscriptionJob> = Result.success(
                    CloudTranscriptionJob(
                        id = "job-ov-1",
                        status = "COMPLETED",
                        detectedLanguage = "en",
                        engineTimelineJson = """
                            {
                              "schemaVersion": 1,
                              "textLayers": [
                                {"id":"ov_s_1","text":"Overlay line","startMs":0,"endMs":1500,"fontId":"oswald","fontSizeSp":28.0,"trackLane":0},
                                {"id":"ov_w_1","text":"Overlay","startMs":0,"endMs":700,"fontId":"oswald","fontSizeSp":31.0,"trackLane":1},
                                {"id":"ov_h_1","text":"CAPTIONS • EN","startMs":0,"endMs":2500,"fontId":"bebas_neue","fontSizeSp":22.0,"trackLane":2}
                              ]
                            }
                        """.trimIndent()
                    )
                )
            },
            localMediaReader = object : LocalMediaReaderPort {
                override suspend fun readBytes(uri: String): Result<ByteArray> = Result.success("m4a".encodeToByteArray())
            },
            nowEpochMs = { 15_000L }
        )
        advanceUntilIdle()

        // 1. Add two parallel video overlays at playhead=2000ms -> distinct lanes & zIndex
        vm.seekTo(2_000L)
        val item = LocalMediaItem("m1", "file:///ov1.mp4", MediaType.VIDEO, 5_000L, 1080, 1920, 1L, "a1", "Cam")
        vm.addVideoOverlayFromMedia(item)
        vm.addVideoOverlayFromMedia(item.copy(id = "m2", uri = "file:///ov2.mp4"))
        advanceUntilIdle()
        val overlays = vm.uiState.value.project!!.videoOverlays
        assertEquals(2, overlays.size)
        assertEquals(setOf(0, 1), overlays.map { it.trackLane }.toSet())
        assertTrue(overlays[1].zIndex > overlays[0].zIndex)

        // 2. Add two parallel audio tracks at playhead=2000ms -> distinct lanes
        vm.addBundledAudio(BundledAudioCatalog.MusicTracks.first())
        vm.addBundledAudio(BundledAudioCatalog.SfxClips.first())
        advanceUntilIdle()
        val audios = vm.uiState.value.project!!.audioClips
        assertEquals(2, audios.size)
        assertEquals(setOf(0, 1), audios.map { it.trackLane }.toSet())

        // 3. Add two manual parallel text layers -> distinct lanes & staggered Y
        vm.addDefaultTextLayer()
        vm.addDefaultTextLayer()
        advanceUntilIdle()
        val manualTexts = vm.uiState.value.project!!.textLayers
        assertEquals(2, manualTexts.size)
        assertEquals(setOf(0, 1), manualTexts.map { it.trackLane }.toSet())
        assertTrue(manualTexts[0].offsetYNorm != manualTexts[1].offsetYNorm)

        // 4. Transcribe selected video overlay -> auto-applies multi-layer captions aligned to overlay start (2000ms)
        vm.selectOverlay(overlays[0].id)
        vm.generateAutoCaptions(captionMode = CloudCaptionMode.MULTI_LAYER)
        advanceUntilIdle()

        val allTexts = vm.uiState.value.project!!.textLayers
        assertEquals(5, allTexts.size)
        val ovSentence = allTexts.first { it.id == "ov_s_1" }
        assertEquals(2_000L, ovSentence.startMs)
        assertEquals(3_500L, ovSentence.endMs)
        assertEquals(setOf(0, 1, 2), allTexts.map { it.trackLane }.toSet())
    }

    @Test
    fun maskTool_targetsSelectedOverlayOrMainClip_andSupportsCancelAndKeyframes() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort()
        )
        advanceUntilIdle()

        // 1. Mask main clip with preview -> commit -> cancel rollback
        vm.openTool(EditorTool.Mask)
        vm.previewActiveMask(LayerMask(shape = MaskShape.HEART, feather = 0.15f))
        assertEquals(MaskShape.HEART, vm.uiState.value.selectedClip?.mask?.shape)
        vm.commitActiveMask()
        vm.cancelSubPanel()
        assertEquals(MaskShape.NONE, vm.uiState.value.selectedClip?.mask?.shape)

        // 2. Commit mask & keyframes on main clip
        vm.openTool(EditorTool.Mask)
        vm.setActiveMask(LayerMask(shape = MaskShape.LINEAR, positionYNorm = 0.4f))
        vm.toggleMaskKeyframeAtPlayhead()
        vm.seekTo(2_000L)
        vm.previewActiveMask(vm.uiState.value.selectedClip!!.mask.copy(positionYNorm = 0.7f))
        vm.commitActiveMask()
        vm.commitSubPanel()

        val clipMask = vm.uiState.value.selectedClip!!.mask
        assertEquals(MaskShape.LINEAR, clipMask.shape)
        assertEquals(2, clipMask.keyframes.size)
        assertEquals(0.4f, clipMask.keyframes[0].positionYNorm, 0.001f)
        assertEquals(0.7f, clipMask.keyframes[1].positionYNorm, 0.001f)

        // 3. When a video overlay is selected, mask edits target the overlay instead of main clip
        vm.addVideoOverlayFromMedia(
            LocalMediaItem(
                id = "ov_item",
                uri = "file:///overlay.mp4",
                type = MediaType.VIDEO,
                durationMs = 4_000L,
                width = 1080,
                height = 1920,
                dateAddedEpochSec = 1L,
                albumId = "a1",
                albumName = "Camera"
            )
        )
        advanceUntilIdle()
        val overlayId = vm.uiState.value.selectedOverlayId!!
        vm.openTool(EditorTool.Mask)
        vm.setActiveMask(LayerMask(shape = MaskShape.CUSTOM, invert = true))
        vm.commitSubPanel()

        val updatedOverlay = vm.uiState.value.project!!.videoOverlays.first { it.id == overlayId }
        assertEquals(MaskShape.CUSTOM, updatedOverlay.mask.shape)
        assertEquals(true, updatedOverlay.mask.invert)
        assertEquals(MaskShape.LINEAR, vm.uiState.value.selectedClip!!.mask.shape)
    }

    @Test
    fun splitAndTransitionCutWorkflow_supportsAllCategoriesPreviewCancelApplyAllAndCommit() = runTest(testDispatcher) {
        assertTrue(TransitionType.byCategory(TransitionCategory.BASE).size >= 12)
        assertTrue(TransitionType.byCategory(TransitionCategory.MATTE).size >= 12)
        assertTrue(TransitionType.byCategory(TransitionCategory.EFFECT).size >= 12)

        val repo = FakeProjectRepository()
        val player = FakePlayerPort()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = player,
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort()
        )
        advanceUntilIdle()

        // Single clip: opening Transitions toolbar shows helpful guidance without opening empty panel
        vm.openTool(EditorTool.Transition)
        assertEquals(EditorTool.None, vm.uiState.value.activeTool)
        assertEquals("Add or split a clip to add a transition", vm.uiState.value.statusMessage)

        // Split clip -> creates 2 clips with NONE on interior cut
        vm.seekTo(2_000L)
        vm.splitSelectedOrPlayheadClip()
        advanceUntilIdle()
        val afterSplit = vm.uiState.value.project!!.clips
        assertEquals(2, afterSplit.size)
        val leftId = afterSplit[0].id
        val rightId = afterSplit[1].id
        assertEquals(TransitionType.NONE, afterSplit[0].transitionOut.type)

        // Tap between-clip [+] opens Transition panel at cut position and selects leftClip
        vm.openTransitionForCut(leftId, rightId)
        assertEquals(EditorTool.Transition, vm.uiState.value.activeTool)
        assertEquals(leftId, vm.uiState.value.selectedClipId)
        assertEquals(leftId, vm.uiState.value.activeTransitionCut?.leftClipId)
        assertEquals(rightId, vm.uiState.value.activeTransitionCut?.rightClipId)

        // Preview transition + cancel rolls back cleanly
        vm.previewClipTransition(
            leftId,
            ClipTransition(type = TransitionType.MATTE_CIRCLE, durationMs = 900L),
            playCutPreview = false
        )
        assertEquals(TransitionType.MATTE_CIRCLE, vm.uiState.value.selectedClip?.transitionOut?.type)
        vm.cancelSubPanel()
        assertEquals(EditorTool.None, vm.uiState.value.activeTool)
        assertEquals(TransitionType.NONE, vm.uiState.value.project!!.clips[0].transitionOut.type)

        // Split again to create 3 clips, test Apply All Cuts (check-check), then undo-safe Commit
        vm.seekTo(3_500L)
        vm.splitSelectedOrPlayheadClip()
        advanceUntilIdle()
        val threeClips = vm.uiState.value.project!!.clips
        assertEquals(3, threeClips.size)

        vm.openTransitionForCut(threeClips[0].id, threeClips[1].id)
        val glitchTrans = ClipTransition(type = TransitionType.FX_RGB_SPLIT, durationMs = 600L)
        vm.applyTransitionToAllCuts(glitchTrans)
        val afterAll = vm.uiState.value.project!!.clips
        assertEquals(TransitionType.FX_RGB_SPLIT, afterAll[0].transitionOut.type)
        assertEquals(TransitionType.FX_RGB_SPLIT, afterAll[1].transitionOut.type)
        assertEquals(TransitionType.NONE, afterAll[2].transitionOut.type)
        assertEquals(EditorTool.None, vm.uiState.value.activeTool)

        // Edit single cut via preview + confirm Commit
        vm.openTransitionForCut(afterAll[1].id, afterAll[2].id)
        vm.previewClipTransition(
            afterAll[1].id,
            ClipTransition(type = TransitionType.BLINK, durationMs = 500L),
            playCutPreview = false
        )
        vm.commitSubPanel()
        assertEquals(TransitionType.BLINK, vm.uiState.value.project!!.clips[1].transitionOut.type)
        assertEquals(TransitionType.FX_RGB_SPLIT, vm.uiState.value.project!!.clips[0].transitionOut.type)
    }

    @Test
    fun stickerLayerTimeline_supportsAddSelectTrimMoveDuplicateLockAndDelete() = runTest(testDispatcher) {
        val repo = FakeProjectRepository()
        val vm = EditorViewModel(
            projectId = "demo_1",
            projectRepository = repo,
            videoPlayer = FakePlayerPort(),
            videoExporter = FakeExporterPort(),
            frameExtractor = FakeExtractorPort()
        )
        advanceUntilIdle()

        vm.addStickerLayer("stk_fire", "Fire", StickerKind.STICKER)
        val firstStickerId = vm.uiState.value.selectedStickerLayerId
        assertNotNull(firstStickerId)
        assertEquals(1, vm.uiState.value.project!!.stickerLayers.size)

        vm.previewStickerTiming(firstStickerId, newStartMs = 200L, newEndMs = 2_400L)
        vm.commitStickerTransform()
        vm.previewMoveStickerLayer(firstStickerId, newStartMs = 500L, laneDirection = 0)
        vm.commitMoveStickerLayer()
        val moved = vm.uiState.value.project!!.stickerLayers.first { it.id == firstStickerId }
        assertEquals(500L, moved.startMs)
        assertEquals(2_700L, moved.endMs)

        // Duplicate via unified selected item bar
        vm.duplicateSelectedItem()
        assertEquals(2, vm.uiState.value.project!!.stickerLayers.size)
        val dupStickerId = vm.uiState.value.selectedStickerLayerId!!
        assertTrue(dupStickerId != firstStickerId)

        // Lock blocks delete until unlocked
        vm.toggleLockSelectedItem()
        assertTrue(vm.uiState.value.isSelectedItemLocked)
        vm.deleteSelectedItem()
        assertEquals(2, vm.uiState.value.project!!.stickerLayers.size)

        vm.toggleLockSelectedItem()
        assertFalse(vm.uiState.value.isSelectedItemLocked)
        vm.deleteSelectedItem()
        assertEquals(1, vm.uiState.value.project!!.stickerLayers.size)
    }

    private class FakeTextStyleRepository : TextStyleRepository {
        private val rows = MutableStateFlow<List<SavedTextStyle>>(emptyList())
        override fun observeAllStyles(): Flow<List<SavedTextStyle>> = rows
        override suspend fun getStyleById(id: String): SavedTextStyle? = rows.value.firstOrNull { it.id == id }
        override suspend fun saveStyle(style: SavedTextStyle) {
            rows.value = rows.value.filterNot { it.id == style.id } + style
        }
        override suspend fun deleteStyle(id: String) {
            rows.value = rows.value.filterNot { it.id == id }
        }
        override suspend fun getPendingSyncStyles(): List<Pair<SavedTextStyle, Boolean>> = emptyList()
        override suspend fun markStyleSynced(id: String) = Unit
        override suspend fun purgeDeletedStyle(id: String) = Unit
        override suspend fun upsertFromRemote(styles: List<SavedTextStyle>) = Unit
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
        override val isApplyingVideoEffects: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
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
