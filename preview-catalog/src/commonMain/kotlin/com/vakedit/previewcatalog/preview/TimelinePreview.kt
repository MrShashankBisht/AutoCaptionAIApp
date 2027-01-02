package com.vakedit.previewcatalog.preview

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
import com.vakedit.core.designsystem.component.VakEditPillButton
import com.vakedit.core.designsystem.component.VakEditPillSize
import com.vakedit.core.designsystem.component.VakEditPillVariant
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.usecase.TrimVideoClipUseCase
import com.vakedit.feature.editor.canvas.TimelineCanvas
import com.vakedit.feature.editor.canvas.TimelineDefaults
import com.vakedit.previewcatalog.fake.FakeFrameExtractorPort
import com.vakedit.previewcatalog.fake.FakeVideoPlayerPort
import com.vakedit.previewcatalog.fixture.VideoProjectFixtures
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
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography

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
            VakEditPillButton(
                text = if (playback.isPlaying) "Pause" else "Play",
                leadingIcon = if (playback.isPlaying) Lucide.Pause else Lucide.Play,
                variant = VakEditPillVariant.Primary,
                size = VakEditPillSize.Compact,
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
            onAddOverlayClick = {},
            onAddTextClick = {},
            onAddStickerClick = {},
            onAddAudioClick = {},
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
    VakEditTheme {
        InteractiveTimelineShowcase(
            modifier = Modifier.padding(vertical = VakEditTheme.spacing.md)
        )
    }
}
