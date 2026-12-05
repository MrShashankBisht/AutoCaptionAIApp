package com.weshot.previewcatalog.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.weshot.core.designsystem.component.WeshotSafeAreaOverlay
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.usecase.UpdateTextLayerUseCase
import com.weshot.feature.editor.canvas.TextOverlayCanvas
import com.weshot.previewcatalog.fake.FakeVideoPlayerPort
import com.weshot.previewcatalog.fixture.VideoProjectFixtures
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

/**
 * Interactive text transform overlay preview backed by [FakeVideoPlayerPort],
 * [UpdateTextLayerUseCase], and [VideoProjectFixtures.lighthouseDemoProject].
 */
@Composable
fun InteractiveTextOverlayShowcase(
    modifier: Modifier = Modifier
) {
    val colors = WeshotTheme.colors
    val spacing = WeshotTheme.spacing
    val shapes = WeshotTheme.shapes
    val typography = WeshotTheme.typography

    val scope = rememberCoroutineScope()
    val fakePlayer = remember { FakeVideoPlayerPort(scope = scope) }
    val textUseCase = remember { UpdateTextLayerUseCase() }

    var project by remember { mutableStateOf(VideoProjectFixtures.lighthouseDemoProject) }
    val playback by fakePlayer.playbackState.collectAsState()
    var selectedLayerId by remember { mutableStateOf<String?>(project.textLayers.firstOrNull()?.id) }
    var snapStatus by remember { mutableStateOf(false to false) }

    LaunchedEffect(project) {
        if (playback.totalDurationMs == 0L) {
            fakePlayer.loadProject(project)
            fakePlayer.seekTo(2_500L)
        }
    }

    val activeLayer = project.textLayers.firstOrNull { it.id == selectedLayerId }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
        modifier = modifier
            .fillMaxWidth()
            .background(colors.backgroundPrimary)
            .padding(spacing.md)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = activeLayer?.let {
                    "Selected: ${it.text} • ${(it.scale * 100f).roundToInt()}% • ${it.rotationDeg.roundToInt()}°"
                } ?: "Tap a text layer to transform",
                style = typography.microBadge,
                color = colors.textSecondary
            )
            if (snapStatus.first || snapStatus.second) {
                Text(
                    text = "SNAPPED",
                    style = typography.microBadge,
                    color = colors.accentPurple
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f)
                .clip(shapes.lg)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF1A2238), Color(0xFF0E111E), Color(0xFF07070A))
                    )
                )
        ) {
            WeshotSafeAreaOverlay(visible = true)

            TextOverlayCanvas(
                textLayers = project.textLayers,
                currentPositionMs = playback.positionMs,
                selectedLayerId = selectedLayerId,
                onSelectLayer = { selectedLayerId = it },
                onTransformPreview = { layerId, xNorm, yNorm, scale, rotationDeg ->
                    textUseCase.updateTextLayer(project, layerId) { layer ->
                        layer.copy(
                            offsetXNorm = xNorm,
                            offsetYNorm = yNorm,
                            scale = scale,
                            rotationDeg = rotationDeg
                        )
                    }.onSuccess { project = it }
                },
                onTransformCommit = {
                    // Snapshot boundary handled by ProjectHistoryStore in Phase 6 EditorViewModel
                },
                onEditLayer = { layerId ->
                    selectedLayerId = layerId
                },
                onDuplicateLayer = { layerId ->
                    textUseCase.duplicateTextLayer(project, layerId).onSuccess { updated ->
                        project = updated
                        selectedLayerId = updated.textLayers.lastOrNull()?.id
                    }
                },
                onDeleteLayer = { layerId ->
                    textUseCase.deleteTextLayer(project, layerId).onSuccess { updated ->
                        project = updated
                        selectedLayerId = updated.textLayers.firstOrNull()?.id
                    }
                },
                onSnapStateChange = { sx, sy -> snapStatus = sx to sy },
                updateTextLayerUseCase = textUseCase,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Preview
@Composable
fun TextOverlayCanvasPreview() {
    WeshotTheme {
        InteractiveTextOverlayShowcase()
    }
}
