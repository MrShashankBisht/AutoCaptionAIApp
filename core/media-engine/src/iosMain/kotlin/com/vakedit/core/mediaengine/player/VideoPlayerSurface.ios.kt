package com.vakedit.core.mediaengine.player

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import com.vakedit.core.domain.port.VideoPlayerPort
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFoundation.AVLayerVideoGravityResizeAspect
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerLayer
import platform.CoreGraphics.CGRectZero
import platform.UIKit.UIColor
import platform.UIKit.UIView

@OptIn(ExperimentalForeignApi::class)
private class PlayerContainerView(player: AVPlayer) : UIView(frame = CGRectZero.readValue()) {
    val playerLayer = AVPlayerLayer.playerLayerWithPlayer(player).apply {
        videoGravity = AVLayerVideoGravityResizeAspect
    }

    init {
        backgroundColor = UIColor.blackColor
        layer.addSublayer(playerLayer)
    }

    override fun layoutSubviews() {
        super.layoutSubviews()
        playerLayer.frame = bounds
    }
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun VideoPlayerSurface(
    player: VideoPlayerPort,
    modifier: Modifier
) {
    val iosPlayer = player as? IosVideoPlayer
    if (iosPlayer == null) {
        Box(modifier = modifier)
        return
    }

    UIKitView(
        modifier = modifier,
        factory = {
            PlayerContainerView(iosPlayer.avPlayer)
        },
        update = { view ->
            if (view.playerLayer.player !== iosPlayer.avPlayer) {
                view.playerLayer.player = iosPlayer.avPlayer
            }
        }
    )
}
