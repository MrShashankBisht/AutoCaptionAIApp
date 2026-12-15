package com.vakedit.core.domain.engine

import com.vakedit.core.domain.model.EvaluatedTransform
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.TextLayer
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Pure Kotlin engine adapter that converts server/AI JSON responses ([EngineTimelineResponse]
 * or serialized [VideoProject] snapshots) into validated [VideoProject] state ready to persist
 * in the local database and render on the timeline automatically.
 */
class ApplyEngineTimelineUseCase(
    private val evaluateKeyframes: EvaluateKeyframesUseCase = EvaluateKeyframesUseCase(),
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase(),
    private val json: Json = engineJson
) {
    fun parseResponse(rawJson: String): Result<EngineTimelineResponse> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Engine JSON payload must not be empty" }
        json.decodeFromString<EngineTimelineResponse>(trimmed)
    }

    fun applyJsonToProject(
        project: VideoProject,
        rawJson: String,
        mode: EngineApplyMode = EngineApplyMode.MERGE,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> {
        val trimmed = rawJson.trim()
        // Allow passing a full VideoProject JSON directly OR an EngineTimelineResponse JSON.
        val asResponse = parseResponse(trimmed)
        if (asResponse.isSuccess) {
            val resp = asResponse.getOrThrow()
            val hasEngineFields = resp.captions.isNotEmpty() ||
                resp.textLayers.isNotEmpty() ||
                resp.videoOverlays.isNotEmpty() ||
                resp.audioClips.isNotEmpty() ||
                resp.clipDirectives.isNotEmpty() ||
                resp.aspectRatio != null ||
                resp.cropMode != null ||
                resp.projectTitle != null
            if (hasEngineFields) {
                return applyToProject(project, resp, mode, updatedAtEpochMs)
            }
        }
        return runCatching {
            val full = json.decodeFromString<VideoProject>(trimmed)
            project.copy(
                title = full.title.ifBlank { project.title },
                aspectRatio = full.aspectRatio,
                cropMode = full.cropMode,
                clips = if (full.clips.isNotEmpty()) {
                    evaluateSpeedCurve.recalculateTimelineOffsets(full.clips)
                } else {
                    project.clips
                },
                videoOverlays = full.videoOverlays,
                textLayers = full.textLayers,
                audioClips = full.audioClips,
                updatedAtEpochMs = updatedAtEpochMs
            )
        }
    }

    fun applyToProject(
        project: VideoProject,
        response: EngineTimelineResponse,
        mode: EngineApplyMode = EngineApplyMode.MERGE,
        updatedAtEpochMs: Long = project.updatedAtEpochMs
    ): Result<VideoProject> = runCatching {
        val convertedCaptions = response.captions.mapIndexed { idx, caption ->
            captionToTextLayer(caption = caption, index = idx, timestampMs = updatedAtEpochMs)
        }
        val sanitizedTextLayers = response.textLayers.mapIndexed { idx, layer ->
            val safeStart = layer.startMs.coerceAtLeast(0L)
            val safeEnd = layer.endMs.coerceAtLeast(safeStart + 80L)
            layer.copy(
                id = layer.id.ifBlank { "engine_txt_${updatedAtEpochMs}_${idx + 1}" },
                text = layer.text.ifBlank { " " },
                startMs = safeStart,
                endMs = safeEnd,
                fontId = layer.fontId.ifBlank { TextLayer.DEFAULT_FONT_ID },
                fontSizeSp = layer.fontSizeSp.coerceIn(8f, 120f),
                lineHeightMultiplier = layer.lineHeightMultiplier.coerceAtLeast(0.5f),
                opacity = layer.opacity.coerceIn(0f, 1f),
                scale = layer.scale.coerceIn(0.2f, 5.0f),
                trackLane = layer.trackLane.coerceAtLeast(0)
            )
        }
        val incomingText = (sanitizedTextLayers + convertedCaptions)

        val nextTextLayers = when (mode) {
            EngineApplyMode.MERGE -> mergeById(project.textLayers, incomingText) { it.id }
            EngineApplyMode.REPLACE_TEXT,
            EngineApplyMode.REPLACE_ALL_OVERLAYS -> {
                val lockedExisting = project.textLayers.filter { it.isLocked }
                mergeById(lockedExisting, incomingText) { it.id }
            }
        }

        val nextOverlays = when (mode) {
            EngineApplyMode.REPLACE_ALL_OVERLAYS -> {
                val locked = project.videoOverlays.filter { it.isLocked }
                mergeById(locked, response.videoOverlays) { it.id }
            }
            else -> mergeById(project.videoOverlays, response.videoOverlays) { it.id }
        }

        val nextAudio = when (mode) {
            EngineApplyMode.REPLACE_ALL_OVERLAYS -> {
                val locked = project.audioClips.filter { it.isLocked }
                mergeById(locked, response.audioClips) { it.id }
            }
            else -> mergeById(project.audioClips, response.audioClips) { it.id }
        }

        val nextClips = applyClipDirectives(project.clips, response.clipDirectives)
            .let(evaluateSpeedCurve::recalculateTimelineOffsets)

        project.copy(
            title = response.projectTitle?.takeIf { it.isNotBlank() } ?: project.title,
            aspectRatio = response.aspectRatio ?: project.aspectRatio,
            cropMode = response.cropMode ?: project.cropMode,
            clips = nextClips,
            videoOverlays = nextOverlays,
            textLayers = nextTextLayers,
            audioClips = nextAudio,
            updatedAtEpochMs = updatedAtEpochMs
        )
    }

    fun exportToResponseJson(project: VideoProject): String {
        val payload = EngineTimelineResponse(
            schemaVersion = 1,
            projectTitle = project.title,
            aspectRatio = project.aspectRatio,
            cropMode = project.cropMode,
            textLayers = project.textLayers,
            videoOverlays = project.videoOverlays,
            audioClips = project.audioClips
        )
        return json.encodeToString(payload)
    }

    private fun captionToTextLayer(
        caption: EngineTextCaption,
        index: Int,
        timestampMs: Long
    ): TextLayer {
        val safeStart = caption.startMs.coerceAtLeast(0L)
        val safeEnd = caption.endMs.coerceAtLeast(safeStart + TextLayer.MIN_DURATION_MS)
        val preset = caption.stylePreset
        val style = caption.style

        val fontId = style?.fontId?.takeIf { it.isNotBlank() }
            ?: preset?.fontId
            ?: TextLayer.DEFAULT_FONT_ID
        val textColor = style?.textColorArgb
            ?: style?.textColorHex?.let(::parseHexColorArgbOrNull)
            ?: preset?.textColorArgb
            ?: 0xFFFFFFFFL
        val borderColor = style?.borderColorArgb
            ?: style?.borderColorHex?.let(::parseHexColorArgbOrNull)
            ?: preset?.borderColorArgb
        val hasShadow = style?.hasShadow ?: preset?.hasShadow ?: false
        val offsetX = (style?.offsetXNorm ?: 0.5f).coerceIn(0.05f, 0.95f)
        val offsetY = (style?.offsetYNorm ?: 0.76f).coerceIn(0.05f, 0.95f)
        val scale = (style?.scale ?: 1.0f).coerceIn(0.2f, 5.0f)
        val rotation = style?.rotationDeg ?: 0.0f
        val opacity = (style?.opacity ?: 1.0f).coerceIn(0f, 1f)
        val layerId = caption.id?.takeIf { it.isNotBlank() } ?: "engine_txt_${timestampMs}_${index + 1}"

        val baseTransform = EvaluatedTransform(
            offsetXNorm = offsetX,
            offsetYNorm = offsetY,
            scale = scale,
            rotationDeg = rotation,
            opacity = opacity
        )
        val keyframes = when {
            caption.keyframes.isNotEmpty() -> caption.keyframes
            caption.animationPreset != null -> evaluateKeyframes.buildPresetKeyframes(
                preset = caption.animationPreset,
                durationMs = safeEnd - safeStart,
                base = baseTransform,
                idPrefix = "${layerId}_kf"
            )
            else -> emptyList()
        }

        return TextLayer(
            id = layerId,
            text = caption.text.ifBlank { " " },
            startMs = safeStart,
            endMs = safeEnd,
            fontId = fontId,
            fontSizeSp = (style?.fontSizeSp ?: TextLayer.DEFAULT_FONT_SIZE_SP).coerceIn(8f, 120f),
            letterSpacingEm = style?.letterSpacingEm ?: 0f,
            lineHeightMultiplier = (style?.lineHeightMultiplier ?: 1.2f).coerceAtLeast(0.5f),
            alignment = style?.alignment ?: TextAlignment.CENTER,
            textColorArgb = textColor,
            borderColorArgb = borderColor,
            hasShadow = hasShadow,
            opacity = opacity,
            offsetXNorm = offsetX,
            offsetYNorm = offsetY,
            scale = scale,
            rotationDeg = rotation,
            trackLane = (style?.trackLane ?: 0).coerceAtLeast(0),
            keyframes = keyframes,
            isLocked = caption.isLocked
        )
    }

    private fun applyClipDirectives(
        clips: List<com.vakedit.core.domain.model.VideoClip>,
        directives: List<EngineClipDirective>
    ): List<com.vakedit.core.domain.model.VideoClip> {
        if (directives.isEmpty()) return clips
        return clips.mapIndexed { idx, clip ->
            val dir = directives.firstOrNull {
                (it.clipId != null && it.clipId == clip.id) || (it.clipIndex != null && it.clipIndex == idx)
            } ?: return@mapIndexed clip
            if (clip.isLocked && dir.isLocked != false) return@mapIndexed clip
            clip.copy(
                lutFilter = dir.lutFilter ?: clip.lutFilter,
                lutIntensity = dir.lutIntensity?.coerceIn(0f, 1f) ?: clip.lutIntensity,
                volume = dir.volume?.coerceIn(0f, 1f) ?: clip.volume,
                isMuted = dir.isMuted ?: clip.isMuted,
                speedCurve = dir.speedCurve?.takeIf { it.isNotEmpty() } ?: clip.speedCurve,
                isLocked = dir.isLocked ?: clip.isLocked
            )
        }
    }

    private fun <T> mergeById(
        existing: List<T>,
        incoming: List<T>,
        idOf: (T) -> String
    ): List<T> {
        if (incoming.isEmpty()) return existing
        val incomingById = incoming.associateBy(idOf)
        val merged = existing.map { item -> incomingById[idOf(item)] ?: item }.toMutableList()
        val existingIds = existing.mapTo(mutableSetOf(), idOf)
        incoming.forEach { item ->
            if (idOf(item) !in existingIds) {
                merged.add(item)
            }
        }
        return merged
    }

    companion object {
        val engineJson: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
            encodeDefaults = true
        }

        fun parseHexColorArgbOrNull(hex: String): Long? {
            val clean = hex.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
            val parsed = clean.toLongOrNull(16) ?: return null
            return when (clean.length) {
                6 -> 0xFF000000L or parsed
                8 -> parsed and 0xFFFFFFFFL
                else -> null
            }
        }
    }
}
