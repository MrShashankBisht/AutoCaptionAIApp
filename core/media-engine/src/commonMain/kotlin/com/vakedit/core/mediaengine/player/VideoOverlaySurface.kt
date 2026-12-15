package com.vakedit.core.mediaengine.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vakedit.core.domain.port.VideoPlayerPort

/**
 * Renders the hardware video surface for a specific [overlayId] inside [player].
 * Uses TextureView on Android and AVPlayerLayer on iOS so multiple overlays composite
 * cleanly with Compose transforms, rounded corners, and keyframe opacity.
 */
@Composable
expect fun VideoOverlaySurface(
    player: VideoPlayerPort,
    overlayId: String,
    modifier: Modifier = Modifier
)
