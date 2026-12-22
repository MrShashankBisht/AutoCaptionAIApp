package com.vakedit.core.mediaengine.preview

import android.graphics.SurfaceTexture
import android.view.Surface
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android-owned decoder output target backed by an external OpenGL texture.
 * SurfaceTexture updates and texture sampling must happen on the EGL renderer thread.
 */
class AndroidDecodedFrameTarget internal constructor(
    val token: Long,
    val widthPx: Int,
    val heightPx: Int,
    internal val textureId: Int,
    internal val surfaceTexture: SurfaceTexture
) {
    val surface: Surface = Surface(surfaceTexture)
    internal val frameAvailable = AtomicBoolean(false)

    internal fun release() {
        surface.release()
        surfaceTexture.release()
    }
}
