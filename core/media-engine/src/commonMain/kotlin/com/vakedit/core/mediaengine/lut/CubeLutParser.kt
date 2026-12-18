package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.LutFilter
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Parsed 3D Look-Up Table (`size x size x size` RGB values in `0f..1f`),
 * stored in standard `.cube` order (`b` slowest, `g` middle, `r` fastest).
 */
data class CubeLutData(
    val title: String,
    val size: Int,
    val rgbData: FloatArray
) {
    init {
        require(size in 2..64) { "Unsupported 3D LUT size: $size" }
        require(rgbData.size == size * size * size * 3) {
            "Expected ${size * size * size * 3} floats, got ${rgbData.size}"
        }
    }

    /** Returns RGB triplet `(r, g, b)` at lattice index `(ri, gi, bi)`. */
    fun sampleLattice(ri: Int, gi: Int, bi: Int): Triple<Float, Float, Float> {
        val idx = ((bi * size + gi) * size + ri) * 3
        return Triple(rgbData[idx], rgbData[idx + 1], rgbData[idx + 2])
    }

    /**
     * Blends this 3D LUT with an identity LUT by [intensity] (`0.0f..1.0f`).
     */
    fun withIntensity(intensity: Float): CubeLutData {
        val alpha = intensity.coerceIn(0f, 1f)
        if (alpha >= 0.999f) return this
        val denom = (size - 1).toFloat().coerceAtLeast(1f)
        val blended = FloatArray(rgbData.size)
        var offset = 0
        for (b in 0 until size) {
            val idB = b / denom
            for (g in 0 until size) {
                val idG = g / denom
                for (r in 0 until size) {
                    val idR = r / denom
                    blended[offset] = (idR + (rgbData[offset] - idR) * alpha).coerceIn(0f, 1f)
                    blended[offset + 1] = (idG + (rgbData[offset + 1] - idG) * alpha).coerceIn(0f, 1f)
                    blended[offset + 2] = (idB + (rgbData[offset + 2] - idB) * alpha).coerceIn(0f, 1f)
                    offset += 3
                }
            }
        }
        return CubeLutData(title = title, size = size, rgbData = blended)
    }

    /**
     * Converts to `int[r][g][b]` ARGB lattice required by Media3 `SingleColorLut.createFromCube`.
     */
    fun toArgbCube(): Array<Array<IntArray>> =
        Array(size) { r ->
            Array(size) { g ->
                IntArray(size) { b ->
                    val (outR, outG, outB) = sampleLattice(r, g, b)
                    val ri = (outR.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
                    val gi = (outG.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
                    val bi = (outB.coerceIn(0f, 1f) * 255f).roundToInt() and 0xFF
                    (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
                }
            }
        }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLutData) return false
        return title == other.title && size == other.size && rgbData.contentEquals(other.rgbData)
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + size
        result = 31 * result + rgbData.contentHashCode()
        return result
    }
}

/**
 * Pure Kotlin Adobe `.cube` 3D LUT parser with deterministic preset fallback synthesis
 * so every [LutFilter] renders reliably even before optional external `.cube` overrides.
 */
class CubeLutParser {

    fun parse(cubeText: String, fallbackTitle: String = "Custom"): Result<CubeLutData> = runCatching {
        var title = fallbackTitle
        var lutSize = 0
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        val values = ArrayList<Float>()

        cubeText.lineSequence().forEach { rawLine ->
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) return@forEach

            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    title = line.substringAfter(' ').trim().removeSurrounding("\"")
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    lutSize = line.substringAfter(' ').trim().toInt()
                }
                line.startsWith("DOMAIN_MIN", ignoreCase = true) -> {
                    val parts = line.split(WHITESPACE_REGEX)
                    if (parts.size >= 4) {
                        domainMin = floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat())
                    }
                }
                line.startsWith("DOMAIN_MAX", ignoreCase = true) -> {
                    val parts = line.split(WHITESPACE_REGEX)
                    if (parts.size >= 4) {
                        domainMax = floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat())
                    }
                }
                line.startsWith("LUT_1D_SIZE", ignoreCase = true) -> {
                    error("1D LUTs are not supported; expected LUT_3D_SIZE")
                }
                else -> {
                    val parts = line.split(WHITESPACE_REGEX)
                    if (parts.size >= 3) {
                        val r = normalizeChannel(parts[0].toFloat(), domainMin[0], domainMax[0])
                        val g = normalizeChannel(parts[1].toFloat(), domainMin[1], domainMax[1])
                        val b = normalizeChannel(parts[2].toFloat(), domainMin[2], domainMax[2])
                        values.add(r)
                        values.add(g)
                        values.add(b)
                    }
                }
            }
        }

        require(lutSize in 2..64) { "Invalid or missing LUT_3D_SIZE: $lutSize" }
        val expectedFloats = lutSize * lutSize * lutSize * 3
        require(values.size == expectedFloats) {
            "Expected $expectedFloats RGB values for ${lutSize}^3 LUT, found ${values.size}"
        }

        CubeLutData(
            title = title,
            size = lutSize,
            rgbData = values.toFloatArray()
        )
    }

    /**
     * Synthesizes a 17x17x17 3D LUT matching [filter] for deterministic fallback when
     * no `.cube` file bytes are supplied.
     */
    fun createFallbackPreset(filter: LutFilter, size: Int = DEFAULT_FALLBACK_SIZE): CubeLutData {
        val denom = (size - 1).toFloat().coerceAtLeast(1f)
        val data = FloatArray(size * size * size * 3)
        var offset = 0
        for (b in 0 until size) {
            val nb = b / denom
            for (g in 0 until size) {
                val ng = g / denom
                for (r in 0 until size) {
                    val nr = r / denom
                    val (outR, outG, outB) = transformPresetColor(filter, nr, ng, nb)
                    data[offset] = outR.coerceIn(0f, 1f)
                    data[offset + 1] = outG.coerceIn(0f, 1f)
                    data[offset + 2] = outB.coerceIn(0f, 1f)
                    offset += 3
                }
            }
        }
        return CubeLutData(title = filter.displayName, size = size, rgbData = data)
    }

    private fun normalizeChannel(value: Float, min: Float, max: Float): Float {
        val span = (max - min).takeIf { it > 1e-5f } ?: 1f
        return ((value - min) / span).coerceIn(0f, 1f)
    }

    private fun transformPresetColor(
        filter: LutFilter,
        r: Float,
        g: Float,
        b: Float
    ): Triple<Float, Float, Float> = when (filter) {
        LutFilter.NONE -> Triple(r, g, b)
        LutFilter.CINEMATIC -> {
            // Subtle teal shadows + warm highlights + S-curve contrast
            val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
            val cr = sCurve(r) + (luma - 0.35f) * 0.06f
            val cg = sCurve(g) + (0.5f - luma) * 0.02f
            val cb = sCurve(b) + (0.45f - luma) * 0.09f
            Triple(cr, cg, cb)
        }
        LutFilter.FILM -> {
            // Soft lifted blacks, warm midtones, muted saturation
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val satR = luma + (r - luma) * 0.88f
            val satG = luma + (g - luma) * 0.88f
            val satB = luma + (b - luma) * 0.82f
            Triple(
                0.03f + satR * 0.96f,
                0.025f + satG * 0.95f,
                0.02f + satB * 0.91f
            )
        }
        LutFilter.SL_KODAK -> {
            // Golden warm Kodak-inspired midtones and rich contrast
            val cr = sCurve(r).pow(0.95f) * 1.04f
            val cg = sCurve(g).pow(1.0f) * 0.99f
            val cb = sCurve(b).pow(1.08f) * 0.90f
            Triple(cr, cg, cb)
        }
        LutFilter.SL_BLUE -> {
            // Cool slate-blue cast in shadows & midtones
            val cr = sCurve(r) * 0.90f
            val cg = sCurve(g) * 0.97f
            val cb = (sCurve(b) * 1.08f + 0.03f)
            Triple(cr, cg, cb)
        }
        LutFilter.MOODY_BW -> {
            // High-contrast monochrome with warm silver tint
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f)
            val mono = sCurve(luma)
            Triple(mono * 1.01f, mono, mono * 0.97f)
        }
    }

    private fun sCurve(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private companion object {
        const val DEFAULT_FALLBACK_SIZE = 17
        val WHITESPACE_REGEX = Regex("\\s+")
    }
}
