package com.vakedit.core.mediaengine.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vakedit.core.domain.port.VideoPlayerPort

/**
 * Renders the hardware video viewport (`PlayerView` via `AndroidView` on Android,
 * `AVPlayerLayer` via `UIKitView` on iOS) bound to [player].
 */
@Composable
expect fun VideoPlayerSurface(
    player: VideoPlayerPort,
    modifier: Modifier = Modifier
)
