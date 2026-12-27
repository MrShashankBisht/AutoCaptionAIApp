package com.vakedit.server.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.vakedit.server.domain.CaptionMode
import com.vakedit.server.domain.TextAlignment
import com.vakedit.server.domain.UserTextStyleEntity
import com.vakedit.server.whisper.WhisperSegmentDto
import com.vakedit.server.whisper.WhisperWordDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class CaptionTimelineMapperTest {

    private val mapper = CaptionTimelineMapper(ObjectMapper())

    @Test
    fun `multi layer maps sentence lane 0, word lane 1, and header lane 2 with valid timing`() {
        val segments = listOf(
            WhisperSegmentDto(
                segmentIndex = 0,
                startSec = 0.25,
                endSec = 2.10,
                text = "Welcome to VakEdit",
                words = listOf(
                    WhisperWordDto(wordIndex = 0, word = "Welcome", startSec = 0.25, endSec = 0.80),
                    WhisperWordDto(wordIndex = 1, word = "to", startSec = 0.85, endSec = 1.10),
                    WhisperWordDto(wordIndex = 2, word = "VakEdit", startSec = 1.15, endSec = 2.10)
                )
            )
        )

        val json = mapper.mapToEngineTimelineJson(
            jobId = UUID.randomUUID(),
            segments = segments,
            captionMode = CaptionMode.MULTI_LAYER,
            stylePreset = "BOLD_HEADLINE",
            customStyle = null,
            detectedLanguage = "en"
        )

        val root = ObjectMapper().readTree(json)
        assertEquals(1, root["schemaVersion"].asInt())
        val layers = root["textLayers"]
        assertEquals(5, layers.size()) // 1 sentence + 3 words + 1 header

        val lanes = layers.map { it["trackLane"].asInt() }.toSet()
        assertEquals(setOf(0, 1, 2), lanes)

        val sentence = layers.first { it["trackLane"].asInt() == 0 }
        assertEquals("Welcome to VakEdit", sentence["text"].asText())
        assertEquals("bebas_neue", sentence["fontId"].asText())
        assertEquals(0.80f, sentence["offsetYNorm"].asDouble().toFloat(), 0.001f)

        val word = layers.first { it["trackLane"].asInt() == 1 }
        assertEquals("Welcome", word["text"].asText())
        assertEquals(0.68f, word["offsetYNorm"].asDouble().toFloat(), 0.001f)

        val header = layers.first { it["trackLane"].asInt() == 2 }
        assertEquals("CAPTIONS • EN", header["text"].asText())
        assertEquals(0.18f, header["offsetYNorm"].asDouble().toFloat(), 0.001f)

        layers.forEach { layer ->
            val start = layer["startMs"].asLong()
            val end = layer["endMs"].asLong()
            assertTrue(start >= 0L)
            assertTrue(end > start)
        }
    }

    @Test
    fun `applies custom UserTextStyleEntity and synthesizes words when word timestamps absent`() {
        val customStyle = UserTextStyleEntity(
            userId = UUID.randomUUID(),
            name = "My Neon",
            fontId = "lobster",
            fontSizeSp = 34f,
            letterSpacingEm = 0.05f,
            lineHeightMultiplier = 1.3f,
            alignment = TextAlignment.START,
            textColorArgb = 0xFF00FFAA,
            borderColorArgb = 0xFF111111,
            hasShadow = true,
            opacity = 0.9f,
            scale = 1.1f
        )

        val payload = mapper.mapToEngineTimelinePayload(
            jobId = UUID.randomUUID(),
            segments = listOf(
                WhisperSegmentDto(
                    segmentIndex = 0,
                    startSec = 0.0,
                    endSec = 1.0,
                    text = "Two words",
                    words = emptyList()
                )
            ),
            captionMode = CaptionMode.MULTI_LAYER,
            stylePreset = null,
            customStyle = customStyle
        )

        val sentence = payload.textLayers.first { it.trackLane == 0 }
        assertEquals("lobster", sentence.fontId)
        assertEquals(34f, sentence.fontSizeSp)
        assertEquals(TextAlignment.START, sentence.alignment)
        assertEquals(0xFF00FFAA, sentence.textColorArgb)

        val words = payload.textLayers.filter { it.trackLane == 1 }
        assertEquals(2, words.size)
        assertEquals("Two", words[0].text)
        assertEquals("words", words[1].text)
    }

    @Test
    fun `sentence only mode emits only lane 0`() {
        val payload = mapper.mapToEngineTimelinePayload(
            jobId = UUID.randomUUID(),
            segments = listOf(
                WhisperSegmentDto(segmentIndex = 0, startSec = 1.0, endSec = 2.0, text = "Hello")
            ),
            captionMode = CaptionMode.SENTENCE_ONLY,
            stylePreset = "clean_sans",
            customStyle = null
        )

        assertEquals(1, payload.textLayers.size)
        assertEquals(0, payload.textLayers[0].trackLane)
        assertEquals("poppins", payload.textLayers[0].fontId)
        assertEquals(1, payload.segments.size)
        assertEquals(false, payload.segments[0].hasWordTimestamps)
    }
}
