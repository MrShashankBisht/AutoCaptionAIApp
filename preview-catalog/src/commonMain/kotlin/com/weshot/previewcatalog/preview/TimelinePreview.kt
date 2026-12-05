package com.weshot.previewcatalog.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pause
import com.composables.icons.lucide.Play
import com.weshot.core.designsystem.component.WeshotPillButton
import com.weshot.core.designsystem.component.WeshotPillSize
import com.weshot.core.designsystem.component.WeshotPillVariant
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.usecase.TrimVideoClipUseCase
import com.weshot.feature.editor.canvas.TimelineCanvas
import com.weshot.feature.editor.canvas.TimelineDefaults
import com.weshot.previewcatalog.fake.FakeFrameExtractorPort
import com.weshot.previewcatalog.fake.FakeVideoPlayerPort
import com.weshot.previewcatalog.fixture.VideoProjectFixtures
import kotlinx.coroutines.launch
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

/**
 * Interactive multi-track timeline preview backed by [FakeVideoPlayerPort],
 * [FakeFrameExtractorPort], and [VideoProjectFixtures.lighthouseDemoProject].
 */
@Composable
fun InteractiveTimelineShowcase(
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val typography = WeshotTheme.typography

    val scope = rememberCoroutineScope()
    val fakePlayer = remember { FakeVideoPlayerPort(scope = scope) }
    val fakeFrameExtractor = remember { FakeFrameExtractorPort() }
    val trimUseCase = remember { TrimVideoClipUseCase() }

    var project by remember { mutableStateOf(VideoProjectFixtures.lighthouseDemoProject) }
    val playback by fakePlayer.playbackState.collectAsState()

    var pixelsPerMs by remember { mutableFloatStateOf(TimelineDefaults.DEFAULT_PIXELS_PER_MS) }
    var selectedClipId by remember { mutableStateOf<String?>(project.clips.firstOrNull()?.id) }
    var selectedTextLayerId by remember { mutableStateOf<String?>(null) }
    var selectedAudioClipId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(project) {
        if (playback.totalDurationMs == 0L) {
            fakePlayer.loadProject(project)
        } else {
            fakePlayer.updateLiveParameters(project)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.sm)
        ) {
            Text(
                text = "${formatPreviewTimecode(playback.positionMs)} / ${formatPreviewTimecode(playback.totalDurationMs)}",
                style = typography.labelMedium,
                color = colors.textPrimary
            )
            Text(
                text = "Zoom ${(pixelsPerMs * 1000f).roundToInt()} px/s",
                style = typography.microBadge,
                color = colors.textSecondary
            )
            WeshotPillButton(
                text = if (playback.isPlaying) "Pause" else "Play",
                leadingIcon = if (playback.isPlaying) Lucide.Pause else Lucide.Play,
                variant = WeshotPillVariant.Primary,
                size = WeshotPillSize.Compact,
                onClick = {
                    if (playback.isPlaying) fakePlayer.pause() else fakePlayer.play()
                }
            )
        }

        TimelineCanvas(
            project = project,
            positionMs = playback.positionMs,
            pixelsPerMs = pixelsPerMs,
            onPixelsPerMsChange = { pixelsPerMs = it },
            onSeek = { targetMs ->
                if (playback.isPlaying) fakePlayer.pause()
                fakePlayer.seekTo(targetMs)
            },
            selectedClipId = selectedClipId,
            selectedTextLayerId = selectedTextLayerId,
            selectedAudioClipId = selectedAudioClipId,
            onSelectClip = { id ->
                selectedClipId = id
                if (id != null) {
                    selectedTextLayerId = null
                    selectedAudioClipId = null
                }
            },
            onSelectTextLayer = { id ->
                selectedTextLayerId = id
                if (id != null) {
                    selectedClipId = null
                    selectedAudioClipId = null
                }
            },
            onSelectAudioClip = { id ->
                selectedAudioClipId = id
                if (id != null) {
                    selectedClipId = null
                    selectedTextLayerId = null
                }
            },
            onTrimClipPreview = { clipId, newStart, newEnd ->
                trimUseCase(
                    project = project,
                    clipId = clipId,
                    newTrimStartMs = newStart,
                    newTrimEndMs = newEnd
                ).onSuccess { updated ->
                    project = updated
                }
            },
            onTrimClipCommit = {
                scope.launch { fakePlayer.updateLiveParameters(project) }
            },
            onAddClipClick = {},
            onTransitionClick = { _, _ -> },
            frameExtractor = fakeFrameExtractor
        )
    }
}

private fun formatPreviewTimecode(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = (totalSec / 60L).toString().padStart(2, '0')
    val secs = (totalSec % 60L).toString().padStart(2, '0')
    return "$mins:$secs"
}

@Preview
@Composable
fun TimelineCanvasPreview() {
    WeshotTheme {
        InteractiveTimelineShowcase(
            modifier = Modifier.padding(vertical = WeshotTheme.spacing.md)
        )
    }
}
