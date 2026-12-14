package com.weshot.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.weshot.core.designsystem.theme.WeshotTheme
import com.weshot.core.domain.model.AudioCategory
import com.weshot.core.domain.model.AudioClip
import com.weshot.core.domain.model.VideoClip
import com.weshot.core.domain.model.VideoProject
import com.weshot.feature.editor.canvas.TimelineCanvas
import com.weshot.feature.editor.canvas.TimelineDefaults
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DesktopUiVerificationTest {

    @Test
    fun timelineCanvas_32sVideoAndAudio_areNotClampedToViewportWidth() = runComposeUiTest {
        val project = VideoProject(
            id = "p32",
            title = "LONG CLIP",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            clips = listOf(
                VideoClip(
                    id = "clip_32",
                    sourceUri = "long.mp4",
                    sourceDurationMs = 32_000L,
                    trimStartMs = 0L,
                    trimEndMs = 32_000L
                )
            ),
            audioClips = listOf(
                AudioClip(
                    id = "aud_32",
                    assetPath = "long.mp3",
                    title = "Full 32s Audio",
                    category = AudioCategory.DEVICE,
                    startMs = 0L,
                    endMs = 32_000L,
                    sourceDurationMs = 32_000L
                )
            )
        )

        var timelineWidthPx = 0f
        setContent {
            WeshotTheme {
                Box(
                    modifier = Modifier
                        .size(width = 360.dp, height = 300.dp)
                        .onGloballyPositioned { timelineWidthPx = it.boundsInRoot().width }
                ) {
                    TimelineCanvas(
                        project = project,
                        positionMs = 0L,
                        pixelsPerMs = TimelineDefaults.DEFAULT_PIXELS_PER_MS,
                        onPixelsPerMsChange = {},
                        onSeek = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        waitForIdle()
        val expectedMinPx = (32_000L * TimelineDefaults.DEFAULT_PIXELS_PER_MS).roundToInt()
        val videoNodeWidth = onNodeWithContentDescription("Video clip").fetchSemanticsNode().let { node ->
            var cur: androidx.compose.ui.semantics.SemanticsNode? = node
            var maxW = 0f
            while (cur != null) {
                maxW = maxOf(maxW, cur.size.width.toFloat())
                if (cur.size.width >= expectedMinPx - 10) break
                cur = cur.parent
            }
            maxW
        }
        val audioNodeWidth = onNodeWithText("Full 32s Audio").fetchSemanticsNode().let { node ->
            var cur: androidx.compose.ui.semantics.SemanticsNode? = node
            var maxW = 0f
            while (cur != null) {
                maxW = maxOf(maxW, cur.size.width.toFloat())
                if (cur.size.width >= expectedMinPx - 10) break
                cur = cur.parent
            }
            maxW
        }
        assertTrue(
            videoNodeWidth >= expectedMinPx - 10f && videoNodeWidth > timelineWidthPx,
            "Expected 32s video clip width >= $expectedMinPx (and > viewport $timelineWidthPx), got $videoNodeWidth"
        )
        assertTrue(
            audioNodeWidth >= expectedMinPx - 10f && audioNodeWidth > timelineWidthPx,
            "Expected 32s audio clip width >= $expectedMinPx (and > viewport $timelineWidthPx), got $audioNodeWidth"
        )
    }
}
