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
import com.vakedit.core.designsystem.theme.VakEditTheme
import com.vakedit.core.domain.model.SpeedPreset
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.feature.editor.canvas.SpeedCurveEditorPanel
import com.vakedit.previewcatalog.fake.FakeVideoPlayerPort
import com.vakedit.previewcatalog.fixture.VideoProjectFixtures
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.math.roundToInt

/**
 * Interactive Bezier Speed Curve preview driven by [FakeVideoPlayerPort] and
 * [VideoProjectFixtures.speedRampShowcaseProject].
 */
@Composable
fun InteractiveSpeedCurveShowcase(
    modifier: Modifier = Modifier
) {
    val colors = VakEditTheme.colors
    val spacing = VakEditTheme.spacing
    val typography = VakEditTheme.typography

    val scope = rememberCoroutineScope()
    val fakePlayer = remember { FakeVideoPlayerPort(scope = scope) }
    val speedEvaluator = remember { EvaluateSpeedCurveUseCase() }

    var project by remember { mutableStateOf(VideoProjectFixtures.speedRampShowcaseProject) }
    val playback by fakePlayer.playbackState.collectAsState()
    var playheadNorm by remember { mutableFloatStateOf(0.35f) }

    val activeClip = project.clips.first()
    val effectiveMs = remember(activeClip) {
        speedEvaluator.calculateEffectiveDurationMs(activeClip)
    }

    LaunchedEffect(project) {
        if (playback.totalDurationMs == 0L) {
            fakePlayer.loadProject(project)
        } else {
            fakePlayer.updateLiveParameters(project)
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(spacing.md),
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
                text = "Speed Ramp (${activeClip.speedCurve.size} pts)",
                style = typography.labelMedium,
                color = colors.textPrimary
            )
            val liveSpeed = speedEvaluator.interpolateSpeed(activeClip.speedCurve, playheadNorm)
            Text(
                text = "Playhead: ${(playheadNorm * 100f).roundToInt()}% • ${((liveSpeed * 10f).roundToInt() / 10f)}x • ${effectiveMs}ms",
                style = typography.microBadge,
                color = colors.accentPurple
            )
        }

        SpeedCurveEditorPanel(
            speedCurve = activeClip.speedCurve,
            playheadNormalizedTime = playheadNorm,
            onCurvePreview = { updatedCurve ->
                project = project.copy(
                    clips = project.clips.mapIndexed { idx, clip ->
                        if (idx == 0) clip.copy(speedCurve = updatedCurve) else clip
                    }
                )
            },
            onCurveCommit = { updatedCurve ->
                project = project.copy(
                    clips = project.clips.mapIndexed { idx, clip ->
                        if (idx == 0) clip.copy(speedCurve = updatedCurve) else clip
                    }
                )
            },
            onPlayheadScrub = { t ->
                playheadNorm = t
                val targetMs = (t * effectiveMs).toLong()
                fakePlayer.seekTo(targetMs)
            },
            speedCurveEvaluator = speedEvaluator
        )
    }
}

@Preview
@Composable
fun SpeedCurveCanvasPreview() {
    VakEditTheme {
        InteractiveSpeedCurveShowcase()
    }
}

@Preview
@Composable
fun SpeedCurveHeroPresetPreview() {
    VakEditTheme {
        var curve by remember { mutableStateOf(SpeedPreset.HERO.points) }
        var playhead by remember { mutableFloatStateOf(0.5f) }
        SpeedCurveEditorPanel(
            speedCurve = curve,
            playheadNormalizedTime = playhead,
            onCurvePreview = { curve = it },
            onCurveCommit = { curve = it },
            onPlayheadScrub = { playhead = it },
            modifier = Modifier
                .background(VakEditTheme.colors.backgroundPrimary)
                .padding(VakEditTheme.spacing.md)
        )
    }
}
