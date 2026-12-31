package com.vakedit.core.mediaengine.preview

import android.graphics.SurfaceTexture
import android.view.Surface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val _frameSequence = MutableStateFlow(0L)
    internal val frameSequence: StateFlow<Long> = _frameSequence.asStateFlow()

    internal fun markFrameAvailable() {
        frameAvailable.set(true)
        _frameSequence.value += 1L
    }

    internal fun release() {
        surface.release()
        surfaceTexture.release()
    }
}
