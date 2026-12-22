package com.vakedit.core.mediaengine

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.preview.AndroidEglPreviewRenderer
import com.vakedit.core.mediaengine.preview.AndroidMediaCodecVideoDecoderFactory
import com.vakedit.core.mediaengine.preview.AndroidPreviewOutputRegistry
import com.vakedit.core.mediaengine.preview.VideoDecoderConfiguration
import com.vakedit.core.mediaengine.preview.VideoDecoderSession
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class AndroidMediaCodecVideoDecoderTest {

    @Test
    fun decodesAFrameIntoAnEglOwnedExternalTexture() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceFile = File("/data/local/tmp/speech_720p.mp4")
        check(sourceFile.isFile) {
            "Missing test media at ${sourceFile.absolutePath}; stage the emulator test assets first"
        }

        val renderer = AndroidEglPreviewRenderer(AndroidPreviewOutputRegistry())
        val factory = AndroidMediaCodecVideoDecoderFactory(
            context = context,
            assetResolver = OfflineAssetResolver(context, null),
            renderer = renderer
        )
        var decoder: VideoDecoderSession? = null

        try {
            renderer.initialize()
            val decoderSession = factory.create(
                VideoDecoderConfiguration(
                    sourceUri = Uri.fromFile(sourceFile).toString(),
                    trimStartUs = 0L,
                    trimEndUs = 2_500_000L
                )
            )
            decoder = decoderSession
            decoderSession.prepare()
            decoderSession.start()

            val frame = withTimeout(15_000L) {
                decoderSession.latestFrame.filterNotNull().first()
            }
            assertTrue(frame.width > 0)
            assertTrue(frame.height > 0)
            assertTrue(frame.presentationTimeUs >= 0L)
        } finally {
            decoder?.release()
            renderer.release()
        }
    }
}
