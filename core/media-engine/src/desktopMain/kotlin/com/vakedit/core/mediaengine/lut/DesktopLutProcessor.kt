package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.LayerMask
import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.domain.model.MaskShape
import com.vakedit.core.domain.usecase.EvaluateMaskUseCase
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import kotlin.math.roundToInt

/**
 * Loads `.cube` 3D LUTs via [OfflineAssetResolver] and performs fast trilinear 3D LUT color
 * grading directly on BGRA pixel buffers for Desktop live playback and offline export.
 */
class DesktopLutProcessor(
    private val assetResolver: OfflineAssetResolver,
    private val cubeLutParser: CubeLutParser = CubeLutParser(),
    private val evaluateMask: EvaluateMaskUseCase = EvaluateMaskUseCase()
) {
    private val mutex = Mutex()
    private val baseLutCache = mutableMapOf<LutFilter, CubeLutData>()
    private val blendedLutCache = mutableMapOf<String, CubeLutData>()

    suspend fun getLut(filter: LutFilter, intensity: Float): CubeLutData? {
        if (filter == LutFilter.NONE || intensity <= 0.001f) return null
        val clamped = intensity.coerceIn(0f, 1f)
        val quantized = (clamped * 100f).roundToInt()
        val cacheKey = "${filter.id}:$quantized"

        return mutex.withLock {
            blendedLutCache[cacheKey]?.let { return@withLock it }

            val base = baseLutCache[filter] ?: run {
                val parsed = filter.cubeAssetPath?.let { path ->
                    assetResolver.readAssetBytes(path)?.decodeToString()?.let { text ->
                        cubeLutParser.parse(text, fallbackTitle = filter.displayName).getOrNull()
                    }
                } ?: cubeLutParser.createFallbackPreset(filter)
                baseLutCache[filter] = parsed
                parsed
            }

            val blended = if (quantized >= 100) base else base.withIntensity(quantized / 100f)
            blendedLutCache[cacheKey] = blended
            blended
        }
    }

    /**
     * Applies [lut] in-place on a BGRA8888 pixel buffer (`[B, G, R, A]` per pixel) using
     * trilinear lattice interpolation.
     */
    fun applyLutInPlaceBgra(bgra: ByteArray, lut: CubeLutData) {
        val size = lut.size
        val maxIdx = size - 1
        val maxIdxF = maxIdx.toFloat()
        val rgb = lut.rgbData
        val stride = size

        var i = 0
        val len = bgra.size - 3
        while (i <= len) {
            val bNorm = (bgra[i].toInt() and 0xFF) / 255f
            val gNorm = (bgra[i + 1].toInt() and 0xFF) / 255f
            val rNorm = (bgra[i + 2].toInt() and 0xFF) / 255f

            val rPos = rNorm * maxIdxF
            val gPos = gNorm * maxIdxF
            val bPos = bNorm * maxIdxF

            val r0 = rPos.toInt().coerceIn(0, maxIdx)
            val g0 = gPos.toInt().coerceIn(0, maxIdx)
            val b0 = bPos.toInt().coerceIn(0, maxIdx)
            val r1 = (r0 + 1).coerceAtMost(maxIdx)
            val g1 = (g0 + 1).coerceAtMost(maxIdx)
            val b1 = (b0 + 1).coerceAtMost(maxIdx)

            val fr = rPos - r0
            val fg = gPos - g0
            val fb = bPos - b0

            val idx000 = ((b0 * stride + g0) * stride + r0) * 3
            val idx100 = ((b0 * stride + g0) * stride + r1) * 3
            val idx010 = ((b0 * stride + g1) * stride + r0) * 3
            val idx110 = ((b0 * stride + g1) * stride + r1) * 3
            val idx001 = ((b1 * stride + g0) * stride + r0) * 3
            val idx101 = ((b1 * stride + g0) * stride + r1) * 3
            val idx011 = ((b1 * stride + g1) * stride + r0) * 3
            val idx111 = ((b1 * stride + g1) * stride + r1) * 3

            val outR = trilinear(
                rgb[idx000], rgb[idx100], rgb[idx010], rgb[idx110],
                rgb[idx001], rgb[idx101], rgb[idx011], rgb[idx111],
                fr, fg, fb
            )
            val outG = trilinear(
                rgb[idx000 + 1], rgb[idx100 + 1], rgb[idx010 + 1], rgb[idx110 + 1],
                rgb[idx001 + 1], rgb[idx101 + 1], rgb[idx011 + 1], rgb[idx111 + 1],
                fr, fg, fb
            )
            val outB = trilinear(
                rgb[idx000 + 2], rgb[idx100 + 2], rgb[idx010 + 2], rgb[idx110 + 2],
                rgb[idx001 + 2], rgb[idx101 + 2], rgb[idx011 + 2], rgb[idx111 + 2],
                fr, fg, fb
            )

            bgra[i] = (outB.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
            bgra[i + 1] = (outG.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
            bgra[i + 2] = (outR.coerceIn(0f, 1f) * 255f).roundToInt().toByte()
            i += 4
        }
    }

    fun bgrToBgraImage(
        bgrBytes: ByteArray,
        width: Int,
        height: Int,
        srcStride: Int,
        lut: CubeLutData?,
        mask: LayerMask? = null,
        maskTimeOffsetMs: Long = 0L
    ): Image {
        val bgra = ByteArray(width * height * 4)
        var dst = 0
        for (y in 0 until height) {
            var src = y * srcStride
            for (x in 0 until width) {
                bgra[dst] = bgrBytes[src]
                bgra[dst + 1] = bgrBytes[src + 1]
                bgra[dst + 2] = bgrBytes[src + 2]
                bgra[dst + 3] = 0xFF.toByte()
                src += 3
                dst += 4
            }
        }
        if (lut != null) {
            applyLutInPlaceBgra(bgra, lut)
        }
        val activeMask = mask?.takeIf { it.shape != MaskShape.NONE }?.let {
            evaluateMask.evaluate(it, maskTimeOffsetMs)
        }
        if (activeMask != null) {
            applyMaskInPlaceBgra(bgra, width, height, activeMask)
        }
        val alphaType = if (activeMask != null) ColorAlphaType.PREMUL else ColorAlphaType.OPAQUE
        val info = ImageInfo(width, height, ColorType.BGRA_8888, alphaType)
        return Image.makeRaster(info, bgra, width * 4)
    }

    private fun applyMaskInPlaceBgra(
        bgra: ByteArray,
        width: Int,
        height: Int,
        mask: LayerMask
    ) {
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        val invW = 1f / width.coerceAtLeast(1).toFloat()
        val invH = 1f / height.coerceAtLeast(1).toFloat()
        var dst = 0
        for (y in 0 until height) {
            val v = (y + 0.5f) * invH
            for (x in 0 until width) {
                val u = (x + 0.5f) * invW
                val ma = evaluateMask.evaluateMaskAlpha(mask, u, v, aspect)
                if (ma <= 0.001f) {
                    bgra[dst] = 0
                    bgra[dst + 1] = 0
                    bgra[dst + 2] = 0
                    bgra[dst + 3] = 0
                } else if (ma < 0.999f) {
                    val b = ((bgra[dst].toInt() and 0xFF) * ma).roundToInt().coerceIn(0, 255)
                    val g = ((bgra[dst + 1].toInt() and 0xFF) * ma).roundToInt().coerceIn(0, 255)
                    val r = ((bgra[dst + 2].toInt() and 0xFF) * ma).roundToInt().coerceIn(0, 255)
                    val a = (255f * ma).roundToInt().coerceIn(0, 255)
                    bgra[dst] = b.toByte()
                    bgra[dst + 1] = g.toByte()
                    bgra[dst + 2] = r.toByte()
                    bgra[dst + 3] = a.toByte()
                }
                dst += 4
            }
        }
    }

    private fun trilinear(
        c000: Float, c100: Float, c010: Float, c110: Float,
        c001: Float, c101: Float, c011: Float, c111: Float,
        fr: Float, fg: Float, fb: Float
    ): Float {
        val c00 = c000 + (c100 - c000) * fr
        val c10 = c010 + (c110 - c010) * fr
        val c01 = c001 + (c101 - c001) * fr
        val c11 = c011 + (c111 - c011) * fr
        val c0 = c00 + (c10 - c00) * fg
        val c1 = c01 + (c11 - c01) * fg
        return c0 + (c1 - c0) * fb
    }
}
