package com.vakedit.core.mediaengine.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.vakedit.core.domain.port.VideoPlayerPort
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.AVLayerVideoGravityResizeAspectFill
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerLayer
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIColor
import platform.UIKit.UIView

@OptIn(ExperimentalForeignApi::class)
private class OverlayPlayerContainerView(player: AVPlayer) : UIView(frame = CGRectZero.readValue()) {
    val playerLayer = AVPlayerLayer.playerLayerWithPlayer(player).apply {
        videoGravity = AVLayerVideoGravityResizeAspectFill
    }

    init {
        backgroundColor = UIColor.clearColor
        opaque = false
        layer.addSublayer(playerLayer)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        playerLayer.frame = bounds
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun VideoOverlaySurface(
    player: VideoPlayerPort,
    overlayId: String,
    modifier: Modifier
) {
    val iosPlayer = player as? IosVideoPlayer
    if (iosPlayer == null) {
        Box(modifier = modifier)
        return
    }

    val revision by iosPlayer.overlayRevision.collectAsState()
    val overlayAv = remember(iosPlayer, overlayId, revision) {
        iosPlayer.getOverlayPlayer(overlayId)
    }

    if (overlayAv == null) {
        Box(modifier = modifier)
        return
    }

    UIKitView(
        modifier = modifier,
        factory = {
            OverlayPlayerContainerView(overlayAv)
        },
        update = { view ->
            if (view.playerLayer.player !== overlayAv) {
                view.playerLayer.player = overlayAv
            }
        }
    )
}
