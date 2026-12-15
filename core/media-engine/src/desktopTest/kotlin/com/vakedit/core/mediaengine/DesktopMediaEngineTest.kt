package com.vakedit.core.mediaengine

import com.vakedit.core.domain.model.LutFilter
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.CubeLutParser
import com.vakedit.core.mediaengine.lut.DesktopLutProcessor
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopMediaEngineTest {

    @Test
    fun lutProcessor_appliesTrilinearLutToBgraPixels() = runTest {
        val resolver = OfflineAssetResolver()
        val processor = DesktopLutProcessor(resolver, CubeLutParser())
        val lut = processor.getLut(LutFilter.MOODY_BW, 1.0f)
        assertNotNull(lut)

        // Pure red pixel in BGRA (B=0, G=0, R=255, A=255)
        val bgra = byteArrayOf(0x00, 0x00, 0xFF.toByte(), 0xFF.toByte())
        processor.applyLutInPlaceBgra(bgra, lut)

        // Moody B&W should desaturate pure red so B and G become non-zero close to R
        val b = bgra[0].toInt() and 0xFF
        val g = bgra[1].toInt() and 0xFF
        val r = bgra[2].toInt() and 0xFF
        assertTrue(b > 20 && g > 20, "Expected desaturated B&W channels, got R=$r G=$g B=$b")
        assertEquals(0xFF, bgra[3].toInt() and 0xFF)
    }
}
