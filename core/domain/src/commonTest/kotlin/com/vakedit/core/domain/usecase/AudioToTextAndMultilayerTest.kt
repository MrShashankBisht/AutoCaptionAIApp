package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CaptionAnimationStyle
import com.vakedit.core.domain.model.CaptionWord
import com.vakedit.core.domain.model.TextApplicationMode
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.TextStylePreset
import com.vakedit.core.domain.model.TranscriptionSegmentItem
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioToTextAndMultilayerTest {

    private val sampleSegments = listOf(
        TranscriptionSegmentItem(
            id = "seg_1",
            text = "Welcome to my channel.",
            startMs = 500L,
            endMs = 2_200L,
            words = listOf(
                CaptionWord("w1", "Welcome", 500L, 900L),
                CaptionWord("w2", "to", 950L, 1_100L),
                CaptionWord("w3", "my", 1_150L, 1_400L),
                CaptionWord("w4", "channel.", 1_450L, 2_200L)
            ),
            hasWordTimestamps = true,
            isSelected = true
        ),
        TranscriptionSegmentItem(
            id = "seg_2",
            text = "Today we learn editing.",
            startMs = 2_500L,
            endMs = 4_500L,
            words = listOf(
                CaptionWord("w5", "Today", 2_500L, 2_900L),
                CaptionWord("w6", "we", 2_950L, 3_200L),
                CaptionWord("w7", "learn", 3_250L, 3_700L),
                CaptionWord("w8", "editing.", 3_750L, 4_500L)
            ),
            hasWordTimestamps = true,
            isSelected = false
        )
    )

    @Test
    fun `single layer mode combines segments into one continuous layer`() {
        var seq = 0
        val useCase = BuildTextLayersFromTranscriptionUseCase { "single_${++seq}" }
        val layers = useCase.buildLayers(
            segments = sampleSegments,
            mode = TextApplicationMode.SINGLE_LAYER,
            applySelectedOnly = false,
            targetTrackLane = 2,
            stylePreset = TextStylePreset.CLEAN_SANS
        ).getOrThrow()

        assertEquals(1, layers.size)
        val layer = layers.first()
        assertEquals("Welcome to my channel. Today we learn editing.", layer.text)
        assertEquals(500L, layer.startMs)
        assertEquals(4_500L, layer.endMs)
        assertEquals(2, layer.trackLane)
        assertEquals(8, layer.words.size)
        assertEquals(TextStylePreset.CLEAN_SANS.fontId, layer.fontId)
    }

    @Test
    fun `sentence multilayer mode creates independent layer per sentence`() {
        var seq = 0
        val useCase = BuildTextLayersFromTranscriptionUseCase { "sent_${++seq}" }
        val layers = useCase.buildLayers(
            segments = sampleSegments,
            mode = TextApplicationMode.SENTENCE_MULTILAYER,
            applySelectedOnly = false,
            targetTrackLane = 1
        ).getOrThrow()

        assertEquals(2, layers.size)
        assertEquals("sent_1", layers[0].id)
        assertEquals("Welcome to my channel.", layers[0].text)
        assertEquals(500L, layers[0].startMs)
        assertEquals(2_200L, layers[0].endMs)
        assertEquals(1, layers[0].trackLane)

        assertEquals("sent_2", layers[1].id)
        assertEquals("Today we learn editing.", layers[1].text)
        assertEquals(2_500L, layers[1].startMs)
        assertEquals(4_500L, layers[1].endMs)
    }

    @Test
    fun `word multilayer mode creates independent layer per word and respects selection`() {
        var seq = 0
        val useCase = BuildTextLayersFromTranscriptionUseCase { "word_${++seq}" }
        val layers = useCase.buildLayers(
            segments = sampleSegments,
            mode = TextApplicationMode.WORD_MULTILAYER,
            applySelectedOnly = true,
            captionAnimation = CaptionAnimationStyle.BOUNCE
        ).getOrThrow()

        assertEquals(4, layers.size)
        assertEquals(listOf("Welcome", "to", "my", "channel."), layers.map { it.text })
        assertEquals(500L, layers[0].startMs)
        assertEquals(900L, layers[0].endMs)
        assertEquals(CaptionAnimationStyle.BOUNCE, layers[0].captionAnimation)
    }

    @Test
    fun `word multilayer mode fails cleanly when word timestamps are unavailable`() {
        val noWords = listOf(
            TranscriptionSegmentItem(
                id = "seg_no_words",
                text = "No word timestamps here",
                startMs = 0L,
                endMs = 2_000L,
                words = emptyList(),
                hasWordTimestamps = false
            )
        )
        val useCase = BuildTextLayersFromTranscriptionUseCase()
        val result = useCase.buildLayers(
            segments = noWords,
            mode = TextApplicationMode.WORD_MULTILAYER
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("unavailable", ignoreCase = true) == true)
    }

    @Test
    fun `split and merge text layers preserve independent timing and words`() {
        val useCase = UpdateTextLayerUseCase { "generated_id" }
        val project = VideoProject(
            id = "proj_1",
            title = "Test",
            createdAtEpochMs = 1_000L,
            updatedAtEpochMs = 1_000L,
            aspectRatio = AspectRatio.RATIO_9_16,
            clips = listOf(
                VideoClip(
                    id = "clip_1",
                    sourceUri = "file:///video.mp4",
                    sourceDurationMs = 10_000L,
                    trimStartMs = 0L,
                    trimEndMs = 10_000L
                )
            ),
            textLayers = listOf(
                TextLayer(
                    id = "txt_1",
                    text = "Welcome to my channel",
                    startMs = 0L,
                    endMs = 4_000L,
                    words = listOf(
                        CaptionWord("w1", "Welcome", 0L, 1_000L),
                        CaptionWord("w2", "to", 1_000L, 2_000L),
                        CaptionWord("w3", "my", 2_000L, 3_000L),
                        CaptionWord("w4", "channel", 3_000L, 4_000L)
                    )
                )
            )
        )

        val splitProject = useCase.splitTextLayer(
            project = project,
            layerId = "txt_1",
            splitAtMs = 2_000L,
            newLayerId = "txt_2"
        ).getOrThrow()

        assertEquals(2, splitProject.textLayers.size)
        assertEquals("Welcome to", splitProject.textLayers[0].text)
        assertEquals(0L, splitProject.textLayers[0].startMs)
        assertEquals(2_000L, splitProject.textLayers[0].endMs)
        assertEquals("my channel", splitProject.textLayers[1].text)
        assertEquals(2_000L, splitProject.textLayers[1].startMs)
        assertEquals(4_000L, splitProject.textLayers[1].endMs)
        assertFalse(splitProject.textLayers[0].id == splitProject.textLayers[1].id)

        val mergedProject = useCase.mergeTextLayers(
            project = splitProject,
            layerIds = setOf("txt_1", "txt_2"),
            mergedLayerId = "txt_merged"
        ).getOrThrow()

        assertEquals(1, mergedProject.textLayers.size)
        assertEquals("txt_merged", mergedProject.textLayers[0].id)
        assertEquals("Welcome to my channel", mergedProject.textLayers[0].text)
        assertEquals(0L, mergedProject.textLayers[0].startMs)
        assertEquals(4_000L, mergedProject.textLayers[0].endMs)
        assertEquals(4, mergedProject.textLayers[0].words.size)
    }
}
