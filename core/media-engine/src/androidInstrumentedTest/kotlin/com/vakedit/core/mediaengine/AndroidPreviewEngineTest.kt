package com.vakedit.core.mediaengine

import android.graphics.SurfaceTexture
import android.net.Uri
import android.view.Surface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.model.ProColorGrade
import com.vakedit.core.domain.model.VideoEffectInstance
import com.vakedit.core.domain.model.VideoEffectType
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.CaptionWord
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.StickerLayer
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.AndroidPcmDecoder
import com.vakedit.core.mediaengine.preview.AndroidPreviewEngine
import com.vakedit.core.mediaengine.preview.AndroidPreviewAudioMixer
import com.vakedit.core.mediaengine.preview.AndroidPreviewOutputRegistry
import com.vakedit.core.mediaengine.preview.PreviewOutputHandle
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertTrue
import android.graphics.Bitmap
import android.graphics.Color
import java.io.FileOutputStream

val context = InstrumentationRegistry.getInstrumentation().targetContext

@RunWith(AndroidJUnit4::class)
class AndroidPreviewEngineTest {

    val stickerFile = File(context.cacheDir, "vakedit-test-sticker.png")

    @Test
    fun opensPlaysAndPausesAProjectOnTheEglPreviewPipeline() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceFile = File("/data/local/tmp/speech_720p.mp4")
        check(sourceFile.isFile) {
            "Missing test media at ${sourceFile.absolutePath}; stage the emulator test assets first"
        }

        val outputTexture = SurfaceTexture(false).apply {
            setDefaultBufferSize(640, 360)
        }
        val outputSurface = Surface(outputTexture)
        val outputRegistry = AndroidPreviewOutputRegistry()
        val output = PreviewOutputHandle("engine-preview", 640, 360)
        outputRegistry.register(output.id, outputSurface)

        val engine = AndroidPreviewEngine(
            context = context,
            assetResolver = OfflineAssetResolver(context, null),
            outputRegistry = outputRegistry,
            audioMixer = AndroidPreviewAudioMixer(AndroidPcmDecoder(context, OfflineAssetResolver(context, null)))
        )
        val project = VideoProject(
            id = "android-preview-engine-test",
            title = "Android Preview Engine Test",
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            clips = listOf(
                VideoClip(
                    id = "main-video",
                    sourceUri = Uri.fromFile(sourceFile).toString(),
                    sourceDurationMs = 2_500L,
                    trimStartMs = 0L,
                    trimEndMs = 2_500L,
                    lutFilter = LutFilter.CINEMATIC,
                    lutIntensity = 0.7f,
                    colorGrade = ProColorGrade(exposure = 0.1f, contrast = 1.1f, saturation = 1.15f),
                    mask = LayerMask(shape = MaskShape.CIRCLE, feather = 0.08f),
                    effects = listOf(
                        VideoEffectInstance(id = "grain", type = VideoEffectType.FILM_GRAIN, intensity = 0.25f),
                        VideoEffectInstance(id = "chroma", type = VideoEffectType.CHROMATIC_ABERRATION, intensity = 0.2f),
                        VideoEffectInstance(id = "glitch", type = VideoEffectType.GLITCH, intensity = 0.1f)
                    )
                )
            ),
            textLayers = listOf(
                TextLayer(
                    id = "caption-layer",
                    text = "VakEdit preview",
                    startMs = 0L,
                    endMs = 2_500L,
                    fontId = "oswald",
                    captionAnimation = CaptionAnimationStyle.KARAOKE_POP,
                    words = listOf(
                        CaptionWord(id = "caption-word", text = "VakEdit", startMs = 0L, endMs = 1_000L)
                    )
                )
            ),
            stickerLayers = listOf(
                StickerLayer(
                    id = "sticker-layer",
                    assetId = stickerFile.absolutePath,
                    label = "Test sticker",
                    startMs = 0L,
                    endMs = 2_500L,
                    offsetXNorm = 0.5f,
                    offsetYNorm = 0.8f,
                    scale = 0.35f
                )
            ),
            videoOverlays = listOf(
                VideoOverlay(
                    id = "picture-in-picture",
                    sourceUri = Uri.fromFile(sourceFile).toString(),
                    title = "Picture in picture",
                    sourceDurationMs = 2_500L,
                    trimStartMs = 0L,
                    trimEndMs = 2_500L,
                    offsetXNorm = 0.75f,
                    offsetYNorm = 0.25f,
                    scale = 0.4f,
                    opacity = 0.85f
                )
            )
        )

        try {
            engine.open(project)
            engine.attachOutput(output)
            assertTrue(engine.state.value.renderedFrames > 0L)
            assertTrue("picture-in-picture" in engine.state.value.activeClipIds)

            engine.play()
            delay(750L)
            engine.pause()
            delay(100L)

            assertTrue(engine.state.value.positionUs > 0L)
            assertTrue(engine.state.value.positionUs < 2_500_000L)
        } finally {
            engine.close()
            outputRegistry.unregister(output.id)
            outputSurface.release()
            outputTexture.release()
            stickerFile.delete()
        }
    }
}
