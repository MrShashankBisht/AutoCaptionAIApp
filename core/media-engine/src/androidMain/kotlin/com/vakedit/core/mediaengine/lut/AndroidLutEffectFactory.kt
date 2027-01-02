package com.vakedit.core.mediaengine.lut

import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.effect.SingleColorLut
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.CropMode
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.VideoClip
import com.vakedit.core.domain.model.VideoOverlay
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlin.math.roundToInt

/**
 * Builds Media3 OpenGL [Effect]s for `.cube` 3D LUT color grading and aspect ratio framing.
 */
@OptIn(UnstableApi::class)
class AndroidLutEffectFactory(
    private val assetResolver: OfflineAssetResolver,
    private val cubeLutParser: CubeLutParser = CubeLutParser()
) {
    private val parsedCache = mutableMapOf<LutFilter, CubeLutData>()

    suspend fun createLutEffect(filter: LutFilter, intensity: Float): Effect? {
        if (filter == LutFilter.NONE || intensity <= 0.001f) return null
        val baseLut = loadLut(filter)
        val adjusted = baseLut.withIntensity(intensity)
        return SingleColorLut.createFromCube(adjusted.toArgbCube())
    }

    suspend fun createClipEffects(
        clip: VideoClip,
        beforeAfterSplitX: Float = 1.0f,
        includeTransition: Boolean = true
    ): List<Effect> = buildList {
        createLutEffect(clip.lutFilter, clip.lutIntensity)?.let(::add)
        val pro = AndroidProVideoGlEffect(
            colorGrade = clip.colorGrade,
            effects = clip.effects,
            mask = clip.mask,
            chromaKey = clip.chromaKey,
            transitionOut = if (includeTransition) clip.transitionOut else com.vakedit.core.domain.model.ClipTransition(),
            clipDurationUs = clip.sourceTrimmedDurationMs * 1_000L,
            opacity = if (clip.isHidden) 0f else clip.opacity,
            beforeAfterSplitX = beforeAfterSplitX
        )
        if (!pro.isNoOp()) add(pro)
    }

    suspend fun createOverlayEffects(overlay: VideoOverlay): List<Effect> = buildList {
        createLutEffect(overlay.lutFilter, overlay.lutIntensity)?.let(::add)
        val pro = AndroidProVideoGlEffect(
            colorGrade = overlay.colorGrade,
            effects = overlay.effects,
            mask = overlay.mask,
            chromaKey = overlay.chromaKey,
            opacity = if (overlay.isHidden) 0f else overlay.opacity
        )
        if (!pro.isNoOp()) add(pro)
    }

    fun createAspectRatioEffect(aspectRatio: AspectRatio, cropMode: CropMode): Effect? {
        val ratio = aspectRatio.ratioValue ?: return null
        val layout = when (cropMode) {
            CropMode.CROP -> Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            CropMode.FIT -> Presentation.LAYOUT_SCALE_TO_FIT
        }
        return Presentation.createForAspectRatio(ratio, layout)
    }

    fun resolveExportDimensions(
        targetShortEdgePx: Int,
        aspectRatio: AspectRatio
    ): Pair<Int, Int> {
        val ratio = aspectRatio.ratioValue ?: (9f / 16f)
        return if (ratio <= 1f) {
            val w = makeEven(targetShortEdgePx)
            val h = makeEven((w / ratio).roundToInt())
            w to h
        } else {
            val h = makeEven(targetShortEdgePx)
            val w = makeEven((h * ratio).roundToInt())
            w to h
        }
    }

    fun createExportPresentationEffect(
        targetShortEdgePx: Int,
        aspectRatio: AspectRatio,
        cropMode: CropMode
    ): Effect {
        val (width, height) = resolveExportDimensions(targetShortEdgePx, aspectRatio)
        val layout = when (cropMode) {
            CropMode.CROP -> Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            CropMode.FIT -> Presentation.LAYOUT_SCALE_TO_FIT
        }
        return Presentation.createForWidthAndHeight(width, height, layout)
    }

    private suspend fun loadLut(filter: LutFilter): CubeLutData {
        parsedCache[filter]?.let { return it }
        val bytes = filter.cubeAssetPath?.let { assetResolver.readAssetBytes(it) }
        val parsed = bytes?.decodeToString()?.let { cubeLutParser.parse(it, filter.displayName).getOrNull() }
            ?: cubeLutParser.createFallbackPreset(filter)
        parsedCache[filter] = parsed
        return parsed
    }

    private fun makeEven(value: Int): Int = if (value % 2 == 0) value else value + 1
}
