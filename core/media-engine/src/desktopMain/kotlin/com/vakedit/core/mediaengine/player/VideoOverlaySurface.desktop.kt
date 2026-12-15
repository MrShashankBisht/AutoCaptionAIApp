package com.vakedit.core.mediaengine.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.vakedit.core.domain.port.VideoPlayerPort

@Composable
actual fun VideoOverlaySurface(
    player: VideoPlayerPort,
    overlayId: String,
    modifier: Modifier
) {
    val desktopPlayer = player as? DesktopVideoPlayer
    if (desktopPlayer == null) {
        Box(modifier = modifier)
        return
    }
    val frameFlow = remember(desktopPlayer, overlayId) {
        desktopPlayer.overlayFrameFlow(overlayId)
    }
    val frame by frameFlow.collectAsState()

    Box(modifier = modifier) {
        frame?.let { bmp ->
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
