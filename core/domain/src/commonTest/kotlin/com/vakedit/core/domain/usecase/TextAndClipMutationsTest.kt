package com.vakedit.core.domain.usecase

import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.AudioClip
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoProject
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextAndClipMutationsTest {

    private val textUseCase = UpdateTextLayerUseCase { "text_dup" }
    private val reorderUseCase = ReorderClipsUseCase(idGenerator = { "clip_dup" })

    private fun sampleProject(): VideoProject {
        val c1 = VideoClip(id = "c1", sourceUri = "file:///1.mp4", sourceDurationMs = 3_000L, timelineStartMs = 0L)
        val c2 = VideoClip(id = "c2", sourceUri = "file:///2.mp4", sourceDurationMs = 5_000L, timelineStartMs = 3_000L)
        val t1 = TextLayer(id = "t1", text = "LIGHTHOUSE", startMs = 0L, endMs = 2_500L)
        val a1 = AudioClip(
            id = "a1",
            assetPath = "files/audio/music_mood_liquid_honey.mp3",
            title = "Liquid Honey",
            startMs = 0L,
            endMs = 8_000L
        )
        return VideoProject(
            id = "proj_1",
            title = "LIGHTHOUSE",
            createdAtEpochMs = 100L,
            updatedAtEpochMs = 100L,
            aspectRatio = AspectRatio.RATIO_4_5,
            cropMode = CropMode.CROP,
            clips = listOf(c1, c2),
            textLayers = listOf(t1),
            audioClips = listOf(a1)
        )
    }

    @Test
    fun `text layer add update duplicate delete and center snap behave cleanly`() {
        val base = sampleProject()
        val added = textUseCase.addTextLayer(
            base,
            TextLayer(id = "t2", text = "SUBTITLE", startMs = 500L, endMs = 1_500L)
        )
        assertEquals(2, added.textLayers.size)

        val updated = textUseCase.updateTextLayer(added, "t1") {
            it.copy(text = "UPDATED", fontId = "bebas_neue")
        }.getOrThrow()
        assertEquals("UPDATED", updated.textLayers.first().text)

        val duplicated = textUseCase.duplicateTextLayer(updated, "t1").getOrThrow()
        assertEquals(3, duplicated.textLayers.size)
        assertEquals("text_dup", duplicated.textLayers.last().id)

        val deleted = textUseCase.deleteTextLayer(duplicated, "t2").getOrThrow()
        assertEquals(2, deleted.textLayers.size)

        val snapped = textUseCase.snapToCenter(offsetXNorm = 0.51f, offsetYNorm = 0.25f)
        assertEquals(0.5f, snapped.offsetXNorm, 0.0001f)
        assertEquals(0.25f, snapped.offsetYNorm, 0.0001f)
        assertTrue(snapped.snappedHorizontalCenter)
        assertFalse(snapped.snappedVerticalCenter)
    }

    @Test
    fun `reorder duplicate and delete clips maintain downstream timeline offsets`() {
        val base = sampleProject()

        val reordered = reorderUseCase.reorder(base, fromIndex = 0, toIndex = 1).getOrThrow()
        assertEquals(listOf("c2", "c1"), reordered.clips.map { it.id })
        assertEquals(0L, reordered.clips[0].timelineStartMs)
        assertEquals(5_000L, reordered.clips[1].timelineStartMs)

        val duplicated = reorderUseCase.duplicateClip(reordered, "c2").getOrThrow()
        assertEquals(listOf("c2", "clip_dup", "c1"), duplicated.clips.map { it.id })
        assertEquals(10_000L, duplicated.clips[2].timelineStartMs)

        val deleted = reorderUseCase.deleteClip(duplicated, "c2").getOrThrow()
        assertEquals(listOf("clip_dup", "c1"), deleted.clips.map { it.id })
        assertEquals(5_000L, deleted.clips[1].timelineStartMs)

        // Deleting last remaining clip is rejected
        val singleClip = reorderUseCase.deleteClip(deleted, "clip_dup").getOrThrow()
        assertTrue(reorderUseCase.deleteClip(singleClip, "c1").isFailure)
    }

    @Test
    fun `VideoProject round-trips cleanly through kotlinx serialization`() {
        val original = sampleProject().let { proj ->
            proj.copy(clips = proj.clips.map { it.copy(lutFilter = LutFilter.SL_KODAK) })
        }
        val json = Json { encodeDefaults = true }
        val encoded = json.encodeToString(VideoProject.serializer(), original)
        val decoded = json.decodeFromString(VideoProject.serializer(), encoded)
        assertEquals(original, decoded)
    }
}
