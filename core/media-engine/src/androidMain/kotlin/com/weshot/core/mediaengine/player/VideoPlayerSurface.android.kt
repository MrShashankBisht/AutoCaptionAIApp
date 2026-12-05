package com.weshot.core.mediaengine.player

import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.weshot.core.domain.port.VideoPlayerPort

@OptIn(UnstableApi::class)
@Composable
actual fun VideoPlayerSurface(
    player: VideoPlayerPort,
    modifier: Modifier
) {
    val androidPlayer = player as? AndroidVideoPlayer
    if (androidPlayer == null) {
        Box(modifier = modifier)
        return
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                this.player = androidPlayer.exoPlayer
            }
        },
        update = { playerView ->
            if (playerView.player !== androidPlayer.exoPlayer) {
                playerView.player = androidPlayer.exoPlayer
            }
        },
        onRelease = { playerView ->
            playerView.player = null
        }
    )
}
