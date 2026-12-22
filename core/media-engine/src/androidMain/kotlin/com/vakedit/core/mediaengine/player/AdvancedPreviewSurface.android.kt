package com.vakedit.core.mediaengine.player

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.vakedit.core.mediaengine.preview.AndroidPreviewEngine
import com.vakedit.core.mediaengine.preview.PreviewEngine
import com.vakedit.core.mediaengine.preview.PreviewOutputHandle
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * SurfaceView output for the advanced EGL preview engine.
 *
 * The Surface is registered only while Android reports it as valid. Destroying this view detaches
 * the output but does not close the preview session or its decoder state.
 */
@Composable
internal fun AdvancedPreviewSurface(
    engine: PreviewEngine,
    modifier: Modifier = Modifier
) {
    val androidEngine = engine as? AndroidPreviewEngine
    if (androidEngine == null) {
        Box(modifier = modifier)
        return
    }

    val scope = rememberCoroutineScope()
    val outputId = remember(engine) { "vakedit-preview-${UUID.randomUUID()}" }
    val callback = remember(androidEngine, outputId) {
        object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                androidEngine.registerOutputSurface(outputId, holder.surface)
                val frame = holder.surfaceFrame
                scope.launch {
                    androidEngine.attachOutput(
                        PreviewOutputHandle(
                            id = outputId,
                            widthPx = frame.width().coerceAtLeast(1),
                            heightPx = frame.height().coerceAtLeast(1)
                        )
                    )
                }
            }

            override fun surfaceChanged(
                holder: SurfaceHolder,
                format: Int,
                width: Int,
                height: Int
            ) {
                if (!holder.surface.isValid) return
                scope.launch {
                    androidEngine.detachOutput(outputId)
                    androidEngine.registerOutputSurface(outputId, holder.surface)
                    androidEngine.attachOutput(
                        PreviewOutputHandle(
                            id = outputId,
                            widthPx = width.coerceAtLeast(1),
                            heightPx = height.coerceAtLeast(1)
                        )
                    )
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                scope.launch {
                    androidEngine.detachOutput(outputId)
                    androidEngine.unregisterOutputSurface(outputId)
                }
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceView(context).apply {
                holder.addCallback(callback)
            }
        },
        onRelease = {
            it.holder.removeCallback(callback)
            scope.launch {
                androidEngine.detachOutput(outputId)
                androidEngine.unregisterOutputSurface(outputId)
            }
        }
    )
}
