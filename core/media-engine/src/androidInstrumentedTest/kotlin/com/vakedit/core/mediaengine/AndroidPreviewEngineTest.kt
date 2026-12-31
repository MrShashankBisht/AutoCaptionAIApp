package com.vakedit.core.mediaengine

import android.graphics.PixelFormat
import android.graphics.SurfaceTexture
import android.media.ImageReader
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

    @Test
    fun rendersNonBlackFrameWithoutLutAndUpdatesAcrossFilterTextAndSeek() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceFile = File("/data/local/tmp/speech_720p.mp4")
        check(sourceFile.isFile) {
            "Missing test media at ${sourceFile.absolutePath}; stage the emulator test assets first"
        }

        val width = 320
        val height = 180
        val imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
        val outputRegistry = AndroidPreviewOutputRegistry()
        val output = PreviewOutputHandle("pixel-regression-preview", width, height)
        outputRegistry.register(output.id, imageReader.surface)

        val engine = AndroidPreviewEngine(
            context = context,
            assetResolver = OfflineAssetResolver(context, null),
            outputRegistry = outputRegistry,
            audioMixer = AndroidPreviewAudioMixer(AndroidPcmDecoder(context, OfflineAssetResolver(context, null)))
        )

        val baseProject = VideoProject(
            id = "pixel-regression-test",
            title = "Pixel Regression Test",
            createdAtEpochMs = 0L,
            updatedAtEpochMs = 0L,
            clips = listOf(
                VideoClip(
                    id = "plain-video",
                    sourceUri = Uri.fromFile(sourceFile).toString(),
                    sourceDurationMs = 2_500L,
                    trimStartMs = 0L,
                    trimEndMs = 2_500L,
                    lutFilter = LutFilter.NONE
                )
            )
        )

        fun acquireAndCountNonBlackPixels(): Int {
            val image = imageReader.acquireLatestImage() ?: return -1
            image.use { img ->
                val plane = img.planes[0]
                val buffer = plane.buffer
                val rowStride = plane.rowStride
                val pixelStride = plane.pixelStride
                var nonBlack = 0
                for (y in 0 until height step 4) {
                    val rowStart = y * rowStride
                    for (x in 0 until width step 4) {
                        val offset = rowStart + x * pixelStride
                        val r = buffer.get(offset).toInt() and 0xFF
                        val g = buffer.get(offset + 1).toInt() and 0xFF
                        val b = buffer.get(offset + 2).toInt() and 0xFF
                        if (r > 8 || g > 8 || b > 8) {
                            nonBlack++
                        }
                    }
                }
                return nonBlack
            }
        }

        try {
            engine.attachOutput(output)
            engine.open(baseProject)
            delay(150L)
            assertTrue(engine.state.value.renderedFrames > 0L, "Expected initial frame rendered")
            val plainNonBlack = acquireAndCountNonBlackPixels()
            assertTrue(
                plainNonBlack > 50,
                "Expected non-black video pixels with LutFilter.NONE, got $plainNonBlack"
            )

            // Regression check: text overlay + live filter update must not corrupt main quad vertexBuffer.
            val withTextAndLut = baseProject.copy(
                clips = baseProject.clips.map {
                    it.copy(
                        lutFilter = LutFilter.CINEMATIC,
                        lutIntensity = 0.8f,
                        colorGrade = ProColorGrade(exposure = 0.25f)
                    )
                },
                textLayers = listOf(
                    TextLayer(
                        id = "regression-text",
                        text = "Live",
                        startMs = 0L,
                        endMs = 2_500L
                    )
                )
            )
            engine.updateProject(withTextAndLut)
            delay(100L)
            engine.updateProject(
                withTextAndLut.copy(
                    clips = withTextAndLut.clips.map { it.copy(lutFilter = LutFilter.NONE) }
                )
            )
            delay(100L)
            val afterTextNonBlack = acquireAndCountNonBlackPixels()
            assertTrue(
                afterTextNonBlack > 50,
                "Expected non-black pixels after text + LUT toggle, got $afterTextNonBlack"
            )

            // Regression check: scrubbing (both full seek and small forward seek) renders non-black frames.
            engine.seekTo(1_000_000L)
            engine.seekTo(1_200_000L)
            delay(100L)
            val afterSeekNonBlack = acquireAndCountNonBlackPixels()
            assertTrue(
                afterSeekNonBlack > 50,
                "Expected non-black pixels after seek, got $afterSeekNonBlack"
            )
        } finally {
            engine.close()
            outputRegistry.unregister(output.id)
            imageReader.close()
        }
    }
}
