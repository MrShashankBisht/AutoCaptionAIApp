package com.vakedit.core.mediaengine.player

import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.vakedit.core.domain.port.VideoPlayerPort

@Composable
actual fun VideoOverlaySurface(
    player: VideoPlayerPort,
    overlayId: String,
    modifier: Modifier
) {
    val androidPlayer = player as? AndroidVideoPlayer
    if (androidPlayer == null) {
        Box(modifier = modifier)
        return
    }

    val revision by androidPlayer.overlayRevision.collectAsState()
    val overlayExo = remember(androidPlayer, overlayId, revision) {
        androidPlayer.getOverlayPlayer(overlayId)
    }

    if (overlayExo == null) {
        Box(modifier = modifier)
        return
    }

    key(overlayId, overlayExo) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                TextureView(context).apply {
                    isOpaque = false
                    tag = overlayExo
                    overlayExo.setVideoTextureView(this)
                }
            },
            update = { textureView ->
                if (textureView.tag !== overlayExo) {
                    textureView.tag = overlayExo
                    overlayExo.setVideoTextureView(textureView)
                }
            },
            onRelease = { textureView ->
                overlayExo.clearVideoTextureView(textureView)
                textureView.tag = null
            }
        )
    }
}
