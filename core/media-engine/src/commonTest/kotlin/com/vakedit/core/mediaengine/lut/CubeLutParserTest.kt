package com.vakedit.core.mediaengine.lut

import com.vakedit.core.domain.model.LutFilter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CubeLutParserTest {

    private val parser = CubeLutParser()

    @Test
    fun `parses valid 2x2x2 cube LUT and applies intensity blending`() {
        val cube = """
            # Sample 3D LUT
            TITLE "Test Warm"
            LUT_3D_SIZE 2
            DOMAIN_MIN 0.0 0.0 0.0
            DOMAIN_MAX 1.0 1.0 1.0
            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 0.8 0.6
        """.trimIndent()

        val result = parser.parse(cube)
        assertTrue(result.isSuccess)
        val data = result.getOrThrow()
        assertEquals("Test Warm", data.title)
        assertEquals(2, data.size)

        val white = data.sampleLattice(ri = 1, gi = 1, bi = 1)
        assertEquals(1.0f, white.first, 1e-4f)
        assertEquals(0.8f, white.second, 1e-4f)
        assertEquals(0.6f, white.third, 1e-4f)

        val half = data.withIntensity(0.5f).sampleLattice(ri = 1, gi = 1, bi = 1)
        assertEquals(1.0f, half.first, 1e-4f)
        assertEquals(0.9f, half.second, 1e-4f)
        assertEquals(0.8f, half.third, 1e-4f)

        val argbCube = data.toArgbCube()
        assertEquals(2, argbCube.size)
        assertEquals(0xFFFFCC99.toInt(), argbCube[1][1][1])
    }

    @Test
    fun `synthesizes fallback 3D LUTs for all LutFilter presets`() {
        LutFilter.entries.forEach { filter ->
            val lut = parser.createFallbackPreset(filter)
            assertEquals(17, lut.size)
            assertEquals(17 * 17 * 17 * 3, lut.rgbData.size)
            assertTrue(lut.rgbData.all { it in 0f..1f })
        }
    }
}
