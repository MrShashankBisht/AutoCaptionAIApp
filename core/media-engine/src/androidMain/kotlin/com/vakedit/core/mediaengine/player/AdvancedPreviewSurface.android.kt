package com.vakedit.core.mediaengine.player

import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.vakedit.core.domain.model.CropMode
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
@OptIn(UnstableApi::class)
@Composable
internal fun AdvancedPreviewSurface(
    engine: PreviewEngine,
    modifier: Modifier = Modifier,
) {
    val androidEngine = engine as? AndroidPreviewEngine
    if (androidEngine == null) {
        Box(modifier = modifier)
        return
    }

    val state by engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    val outputId = remember(engine) { "vakedit-preview-${UUID.randomUUID()}" }
    val callback = remember(androidEngine, outputId) {
        object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                androidEngine.registerOutputSurface(outputId, holder.surface)
                val frame = holder.surfaceFrame
                if (frame.width() > 0 && frame.height() > 0) {
                    scope.launch {
                        androidEngine.attachOutput(
                            PreviewOutputHandle(
                                id = outputId,
                                widthPx = frame.width(),
                                heightPx = frame.height()
                            )
                        )
                    }
                }
            }

            override fun surfaceChanged(
                holder: SurfaceHolder,
                format: Int,
                width: Int,
                height: Int
            ) {
                if (!holder.surface.isValid || width <= 0 || height <= 0) return
                androidEngine.registerOutputSurface(outputId, holder.surface)
                scope.launch {
                    androidEngine.attachOutput(
                        PreviewOutputHandle(
                            id = outputId,
                            widthPx = width,
                            heightPx = height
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
            AspectRatioFrameLayout(context).apply {
                val surfaceView = SurfaceView(context).apply {
                    holder.addCallback(callback)
                }
                addView(
                    surfaceView,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        },
        update = { container ->
            container.resizeMode = if (state.cropMode == CropMode.CROP) {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            container.setAspectRatio(state.aspectRatio.ratioValue ?: 0f)
        },
        onRelease = { container ->
            (container.getChildAt(0) as? SurfaceView)?.holder?.removeCallback(callback)
            scope.launch {
                androidEngine.detachOutput(outputId)
                androidEngine.unregisterOutputSurface(outputId)
            }
        }
    )
}
