package com.vakedit.core.mediaengine

import android.graphics.SurfaceTexture
import android.view.Surface
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vakedit.core.mediaengine.preview.AndroidEglPreviewRenderer
import com.vakedit.core.mediaengine.preview.AndroidPreviewOutputRegistry
import com.vakedit.core.mediaengine.preview.PreviewOutputHandle
import com.vakedit.core.mediaengine.timeline.TimelineFramePlan
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class AndroidEglPreviewRendererTest {

    @Test
    fun attachesRendersAndDetachesAnAndroidSurface() = runBlocking {
        val texture = SurfaceTexture(false).apply {
            setDefaultBufferSize(640, 360)
        }
        val surface = Surface(texture)
        val registry = AndroidPreviewOutputRegistry()
        val renderer = AndroidEglPreviewRenderer(registry)
        val output = PreviewOutputHandle(
            id = "instrumentation-preview",
            widthPx = 640,
            heightPx = 360
        )

        try {
            registry.register(output.id, surface)
            renderer.initialize()
            renderer.attachOutput(output)
            renderer.render(
                plan = TimelineFramePlan(
                    positionMs = 0L,
                    primaryVideo = null,
                    videoOverlays = emptyList(),
                    audioClips = emptyList()
                ),
                decodedFrames = emptyMap()
            )
            assertTrue(surface.isValid)
            // Re-attaching the same output ID (e.g. on surface change) should cleanly replace old surface without throwing.
            renderer.attachOutput(
                PreviewOutputHandle(
                    id = output.id,
                    widthPx = 1280,
                    heightPx = 720
                )
            )
            assertTrue(surface.isValid)
            renderer.detachOutput(output.id)
        } finally {
            renderer.release()
            registry.unregister(output.id)
            surface.release()
            texture.release()
        }
    }
}
