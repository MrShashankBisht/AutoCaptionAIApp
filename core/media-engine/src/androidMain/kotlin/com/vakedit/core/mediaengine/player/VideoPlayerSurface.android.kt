package com.vakedit.core.mediaengine.player

import android.view.Gravity
import android.view.TextureView
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.port.VideoPlayerPort

@OptIn(UnstableApi::class)
@Composable
actual fun VideoPlayerSurface(
    player: VideoPlayerPort,
    modifier: Modifier
) {
    val advancedPlayer = player as? AndroidAdvancedVideoPlayer
    if (advancedPlayer != null) {
        AdvancedPreviewSurface(advancedPlayer.previewEngine, modifier)
        return
    }

    val androidPlayer = player as? AndroidVideoPlayer
    if (androidPlayer == null) {
        Box(modifier = modifier)
        return
    }

    val cropMode by androidPlayer.cropModeFlow.collectAsState()
    val videoSize by androidPlayer.videoSizeFlow.collectAsState()

    AndroidView(
        modifier = modifier,
        factory = { context ->
            val textureView = TextureView(context).apply {
                isOpaque = true
                tag = androidPlayer.exoPlayer
                androidPlayer.exoPlayer.setVideoTextureView(this)
            }
            AspectRatioFrameLayout(context).apply {
                resizeMode = if (cropMode == CropMode.CROP) {
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                } else {
                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                }
                addView(
                    textureView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER
                    )
                )
            }
        },
        update = { container ->
            container.resizeMode = if (cropMode == CropMode.CROP) {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
            if (videoSize.first > 0 && videoSize.second > 0) {
                container.setAspectRatio(videoSize.first.toFloat() / videoSize.second.toFloat())
            }
            val textureView = container.getChildAt(0) as? TextureView
            if (textureView != null && textureView.tag !== androidPlayer.exoPlayer) {
                textureView.tag = androidPlayer.exoPlayer
                androidPlayer.exoPlayer.setVideoTextureView(textureView)
            }
        },
        onRelease = { container ->
            val textureView = container.getChildAt(0) as? TextureView
            if (textureView != null) {
                androidPlayer.exoPlayer.clearVideoTextureView(textureView)
                textureView.tag = null
            }
        }
    )
}
