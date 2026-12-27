package com.vakedit.core.mediaengine

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vakedit.core.domain.engine.ProjectCodec
import com.vakedit.core.domain.history.ProjectHistoryStore
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioCategory
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.AudioDuckingConfig
import com.vakedit.core.domain.model.AudioFxConfig
import com.vakedit.core.domain.model.BlendMode
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.ChromaKeyConfig
import com.vakedit.core.domain.model.ClipTransition
import com.vakedit.core.domain.model.CompoundClipGroup
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.ProjectSnapshot
import com.vakedit.core.domain.model.ProxyState
import com.vakedit.core.domain.model.ReverseAudioMode
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TrackHeaderState
import com.vakedit.core.domain.model.TrackType
import com.vakedit.core.domain.model.TransitionType
import com.vakedit.core.domain.model.VakProjectTemplate
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoEffectInstance
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.VoiceEffectPreset
import com.vakedit.core.domain.port.ExportConfig
import com.vakedit.core.domain.port.ExportFps
import com.vakedit.core.domain.port.ExportProgress
import com.vakedit.core.domain.port.ExportResolution
import com.vakedit.core.domain.port.ProxyProgress
import com.vakedit.core.domain.usecase.SrtExporter
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.AndroidBeatAndSilenceDetector
import com.vakedit.core.mediaengine.audio.AndroidOfflineCaptionEngine
import com.vakedit.core.mediaengine.audio.AndroidPcmDecoder
import com.vakedit.core.mediaengine.audio.AndroidVoiceoverAndTtsEngine
import com.vakedit.core.mediaengine.export.AndroidProxyAndClipTools
import com.vakedit.core.mediaengine.export.AndroidVideoExporter
import com.vakedit.core.mediaengine.lut.AndroidLutEffectFactory
import com.vakedit.core.mediaengine.player.AndroidVideoPlayer
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class VakEditEmulatorE2ETest {

    private lateinit var context: Context
    private lateinit var assetResolver: OfflineAssetResolver
    private lateinit var lutFactory: AndroidLutEffectFactory
    private lateinit var pcmDecoder: AndroidPcmDecoder
    private lateinit var offlineCaptionEngine: AndroidOfflineCaptionEngine
    private lateinit var beatAndSilenceDetector: AndroidBeatAndSilenceDetector
    private lateinit var proxyAndClipTools: AndroidProxyAndClipTools
    private lateinit var ttsEngine: AndroidVoiceoverAndTtsEngine
    private lateinit var exporter: AndroidVideoExporter

    private lateinit var speechMp4: String
    private lateinit var sample4kMp4: String
    private lateinit var greenScreenMp4: String

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        fun stageTestMedia(name: String): String {
            val dst = File(context.cacheDir, name)
            if (!dst.exists()) {
                File("/data/local/tmp/$name").copyTo(dst, overwrite = true)
            }
            return dst.absolutePath
        }
        speechMp4 = stageTestMedia("speech_720p.mp4")
        sample4kMp4 = stageTestMedia("sample_4k.mp4")
        greenScreenMp4 = stageTestMedia("greenscreen.mp4")
        assetResolver = OfflineAssetResolver(context, null)
        lutFactory = AndroidLutEffectFactory(assetResolver)
        pcmDecoder = AndroidPcmDecoder(context, assetResolver)
        offlineCaptionEngine = AndroidOfflineCaptionEngine(context, pcmDecoder)
        beatAndSilenceDetector = AndroidBeatAndSilenceDetector(pcmDecoder)
        proxyAndClipTools = AndroidProxyAndClipTools(context, assetResolver)
        ttsEngine = AndroidVoiceoverAndTtsEngine(context)
        exporter = AndroidVideoExporter(context, assetResolver, lutFactory)
    }

    private fun baseClip(id: String, uri: String, durMs: Long = 3000L): VideoClip =
        VideoClip(
            id = id,
            sourceUri = Uri.fromFile(File(uri)).toString(),
            sourceDurationMs = durMs,
            trimStartMs = 0L,
            trimEndMs = durMs
        )

    private suspend fun runExportAndVerify(project: VideoProject, config: ExportConfig): String {
        var finalUri: String? = null
        var failReason: String? = null
        exporter.exportProject(project, config).collect { prog ->
            when (prog) {
                is ExportProgress.Completed -> finalUri = prog.outputUri
                is ExportProgress.Failed -> failReason = prog.reason
                else -> Unit
            }
        }
        assertTrue(failReason == null, "Export failed: $failReason")
        assertNotNull(finalUri, "Export did not emit Completed")
        return finalUri!!
    }

    private fun queryVideoMetadata(uriStr: String): Pair<Int, Int> {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(context, Uri.parse(uriStr))
            val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) h to w else w to h
        } finally {
            r.release()
        }
    }

    @Test
    fun tc01_projectLifecycleAndSnapshotRestore() {
        val p1 = VideoProject(
            id = "tc01",
            title = "TC01 Lifecycle",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            clips = listOf(baseClip("c1", speechMp4, 5000L), baseClip("c2", greenScreenMp4, 4000L))
        )
        val store = ProjectHistoryStore(p1)
        val snap = ProjectSnapshot("s1", p1.id, "Auto-Save", 2000L, true, ProjectCodec.encode(p1))
        val modified = p1.copy(title = "Modified", clips = listOf(p1.clips.first()))
        store.commit(modified)
        assertEquals(1, store.currentProject.clips.size)

        val restored = ProjectCodec.decode(snap.projectJson)
        store.commit(restored)
        assertEquals(2, store.currentProject.clips.size)
        assertTrue(store.state.value.canUndo)
    }

    @Test
    fun tc02_offlineWhisperKaraokeCaptionsAndExportSrt() = runBlocking {
        val res = offlineCaptionEngine.transcribeOffline(
            sourceUri = Uri.fromFile(File(speechMp4)).toString(),
            languageMode = "en"
        ).getOrThrow()

        assertTrue(res.segments.isNotEmpty(), "Expected offline speech segments")
        val allWords = res.segments.flatMap { it.words }
        assertTrue(allWords.isNotEmpty(), "Expected word-level timestamps")

        val editedWord = allWords.first().copy(text = "VakEdit")
        val firstSeg = res.segments.first()
        val layer = TextLayer(
            id = "cap_tc02",
            text = firstSeg.text,
            startMs = firstSeg.startMs,
            endMs = firstSeg.endMs.coerceAtLeast(firstSeg.startMs + 400L),
            words = listOf(editedWord) + firstSeg.words.drop(1),
            captionAnimation = CaptionAnimationStyle.KARAOKE_POP
        )
        val srt = SrtExporter.toSrt(listOf(layer))
        assertTrue(srt.contains("-->"), "Expected valid .SRT timestamps")

        val project = VideoProject(
            id = "tc02",
            title = "TC02_Captions",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_16_9,
            clips = listOf(baseClip("c1", speechMp4, 4000L)),
            textLayers = listOf(layer)
        )
        val outUri = runExportAndVerify(project, ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC02_Captions"))
        val (w, h) = queryVideoMetadata(outUri)
        assertTrue(w > 0 && h > 0, "Expected valid exported MP4 dimensions, got ${w}x$h")
    }

    @Test
    fun tc03_transitionsBlendModesAndMaskingExport() = runBlocking {
        val c1 = baseClip("c1", speechMp4, 2500L).copy(
            transitionOut = ClipTransition(TransitionType.DISSOLVE, 800L)
        )
        val c2 = baseClip("c2", greenScreenMp4, 2500L).copy(
            blendMode = BlendMode.SCREEN,
            opacity = 0.8f,
            mask = LayerMask(shape = MaskShape.CIRCLE, feather = 0.24f)
        )
        val project = VideoProject(
            id = "tc03",
            title = "TC03_TransitionsMask",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_16_9,
            clips = listOf(c1, c2)
        )
        val outUri = runExportAndVerify(project, ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC03_TransitionsMask"))
        val (w, h) = queryVideoMetadata(outUri)
        assertEquals(1280, w)
        assertEquals(720, h)
    }

    @Test
    fun tc04_freezeReverseCompoundAndUndoRedo() = runBlocking {
        val freezeUri = proxyAndClipTools.extractFreezeFrame(
            sourceUri = Uri.fromFile(File(greenScreenMp4)).toString(),
            positionMs = 1000L,
            outputId = "tc04_ff"
        ).getOrThrow()
        assertTrue(File(Uri.parse(freezeUri).path!!).exists())

        val revUri = proxyAndClipTools.reverseClip(
            sourceUri = Uri.fromFile(File(greenScreenMp4)).toString(),
            clipId = "c2",
            trimStartMs = 0L,
            trimEndMs = 1500L,
            audioMode = ReverseAudioMode.MUTE
        ).getOrThrow()
        assertTrue(File(Uri.parse(revUri).path!!).exists())

        val freezeClip = VideoClip("ff1", Uri.fromFile(File(speechMp4)).toString(), 2000L, isFreezeFrame = true, freezeFrameUri = freezeUri)
        val revClip = baseClip("c2", greenScreenMp4, 1500L).copy(isReversed = true, reversedCacheUri = revUri, isMuted = true)
        val group = CompoundClipGroup("g1", "Intro Group", clipIds = listOf("ff1", "c2"))

        val project = VideoProject(
            id = "tc04",
            title = "TC04_FreezeReverse",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_16_9,
            clips = listOf(freezeClip, revClip),
            compoundGroups = listOf(group),
            trackHeaders = listOf(TrackHeaderState("V1", TrackType.VIDEO, "Main V1", isLocked = true))
        )
        val store = ProjectHistoryStore(project)
        store.commit(project.copy(magneticSnapEnabled = false))
        store.commit(project.copy(rippleDeleteEnabled = false))
        assertTrue(store.state.value.canUndo)
        store.undo()
        store.undo()
        assertTrue(store.currentProject.magneticSnapEnabled)

        val outUri = runExportAndVerify(project, ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC04_FreezeReverse"))
        val (w, h) = queryVideoMetadata(outUri)
        assertTrue(w > 0 && h > 0)
    }

    @Test
    fun tc05_proxy4kGenerationAndOriginal4kExport() = runBlocking {
        val proxyEvents = proxyAndClipTools.generateProxy(
            sourceUri = Uri.fromFile(File(sample4kMp4)).toString(),
            clipId = "c4k",
            targetHeightPx = 720
        ).toList()
        val completed = proxyEvents.filterIsInstance<ProxyProgress.Completed>().firstOrNull()
        assertNotNull(completed, "720p proxy generation failed: $proxyEvents")

        val clipWithProxy = baseClip("c4k", sample4kMp4, 2500L).copy(
            proxyUri = completed.proxyUri,
            proxyState = ProxyState.READY
        )
        val project = VideoProject(
            id = "tc05",
            title = "TC05_4K_Proxy",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_16_9,
            clips = listOf(clipWithProxy),
            proxyModeEnabled = true
        )
        val outUri = runExportAndVerify(project, ExportConfig(ExportResolution.UHD_4K, ExportFps.FPS_30, "TC05_4K_Export"))
        val (w, h) = queryVideoMetadata(outUri)
        assertEquals(3840, w)
        assertEquals(2160, h)
    }

    @Test
    fun tc06_colorGradingEffectsChromaKeyAndReframe() = runBlocking {
        val gradedClip = baseClip("c_fx", greenScreenMp4, 2500L).copy(
            colorGrade = ProColorGrade(exposure = 0.15f, contrast = 1.15f, saturation = 1.2f),
            effects = listOf(VideoEffectInstance("fx1", VideoEffectType.FILM_GRAIN, intensity = 0.5f)),
            chromaKey = ChromaKeyConfig(enabled = true, keyColorArgb = 0xFF00B140L, similarity = 0.35f)
        )
        val project = VideoProject(
            id = "tc06",
            title = "TC06_ColorFxReframe",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_9_16,
            clips = listOf(gradedClip)
        )
        val outUri = runExportAndVerify(project, ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC06_ColorFxReframe"))
        val (w, h) = queryVideoMetadata(outUri)
        assertEquals(720, w)
        assertEquals(1280, h)
    }

    @Test
    fun tc07_ttsVoiceoverDuckingBeatDetectionAndAudioFx() = runBlocking {
        val ttsRes = ttsEngine.synthesizeToAudioFile("Testing VakEdit Audio DSP", "tc07_vo").getOrThrow()
        val beats = beatAndSilenceDetector.detectBeats(Uri.fromFile(File(speechMp4)).toString()).getOrThrow()
        val audioClip = AudioClip(
            id = "a_tc07",
            assetPath = ttsRes.audioUri,
            title = "Voiceover",
            category = AudioCategory.EXTRACTED,
            startMs = 0L,
            endMs = ttsRes.durationMs,
            sourceDurationMs = ttsRes.durationMs,
            isVoiceover = true,
            fxConfig = AudioFxConfig(
                eqBandsDb = listOf(2f, 0f, 3f, 2f, 1f),
                denoiseStrength = 0.4f,
                voicePreset = VoiceEffectPreset.PODCAST,
                normalizeLufs = true
            )
        )
        val project = VideoProject(
            id = "tc07",
            title = "TC07_AudioPro",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_16_9,
            clips = listOf(baseClip("c1", speechMp4, 3000L)),
            audioClips = listOf(audioClip),
            beatMarkers = beats,
            audioDucking = AudioDuckingConfig(enabled = true, strengthDb = -12f)
        )
        val outUri = runExportAndVerify(project, ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC07_AudioPro"))
        val (w, h) = queryVideoMetadata(outUri)
        assertTrue(w > 0 && h > 0)
    }

    @Test
    fun tc08_aiAutoCutSilenceAndFillers(): Unit = runBlocking {
        val project = VideoProject(
            id = "tc08",
            title = "TC08_SilenceCut",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            clips = listOf(baseClip("c1", speechMp4, 5800L))
        )
        val candidates = beatAndSilenceDetector.detectSilenceAndFillers(
            project = project,
            silenceThresholdDb = -30f,
            minSilenceDurationMs = 300L
        ).getOrThrow()
        assertNotNull(candidates)
        Unit
    }

    @Test
    fun tc09_templatesAndBatchMultiAspectExport() = runBlocking {
        val proj = VideoProject(
            id = "tc09",
            title = "TC09_Template",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            aspectRatio = AspectRatio.RATIO_9_16,
            clips = listOf(baseClip("c1", speechMp4, 2000L))
        )
        val tpl = VakProjectTemplate("tpl1", "Reels Template", "Desc", 1000L, AspectRatio.RATIO_9_16, 1, ProjectCodec.encode(proj))
        val decoded = ProjectCodec.decode(tpl.serializedProjectJson)

        val out916 = runExportAndVerify(decoded.copy(aspectRatio = AspectRatio.RATIO_9_16), ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC09_916"))
        val out11 = runExportAndVerify(decoded.copy(aspectRatio = AspectRatio.RATIO_1_1), ExportConfig(ExportResolution.HD_720P, ExportFps.FPS_30, "TC09_11"))
        val (w1, h1) = queryVideoMetadata(out916)
        val (w2, h2) = queryVideoMetadata(out11)
        assertEquals(720, w1)
        assertEquals(1280, h1)
        assertEquals(720, w2)
        assertEquals(720, h2)
    }

    @Test
    fun tc10_errorAndEdgeCaseResilience(): Unit = runBlocking {
        // Missing file fails gracefully without crash
        val missingRes = offlineCaptionEngine.transcribeOffline("file:///nonexistent_missing_file.mp4")
        assertTrue(missingRes.isFailure)

        // Rapid seek & player lifecycle with zero crashes
        val player = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            AndroidVideoPlayer(context, assetResolver, lutFactory)
        }
        val proj = VideoProject(
            id = "tc10",
            title = "TC10_Resilience",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 1000L,
            clips = listOf(baseClip("c1", speechMp4, 3000L))
        )
        player.loadProject(proj)
        player.seekTo(500L)
        player.seekTo(1500L)
        player.seekTo(2500L)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            player.release()
        }
    }
}
