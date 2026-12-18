package com.vakedit.core.mediaengine.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.port.VideoPlayerPort

@Composable
actual fun VideoPlayerSurface(
    player: VideoPlayerPort,
    modifier: Modifier
) {
    val desktopPlayer = player as? DesktopVideoPlayer
    if (desktopPlayer == null) {
        Box(modifier = modifier)
        return
    }
    val frame by desktopPlayer.currentFrameFlow.collectAsState()
    val cropMode by desktopPlayer.cropModeFlow.collectAsState()

    Box(modifier = modifier.background(Color.Black)) {
        frame?.let { bmp ->
            Image(
                bitmap = bmp,
                contentDescription = null,
                contentScale = if (cropMode == CropMode.CROP) ContentScale.Crop else ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
