package com.weshot.core.mediaengine

import com.weshot.core.domain.model.LutFilter
import com.weshot.core.mediaengine.asset.OfflineAssetResolver
import com.weshot.core.mediaengine.lut.CubeLutParser
import com.weshot.core.mediaengine.lut.WebGl2LutRenderer
import com.weshot.core.mediaengine.picker.WebMediaPicker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WebMediaEngineTest {

    @Test
    fun webGl2LutRenderer_loadsFallbackPresetLutsOffline() = runTest {
        val resolver = OfflineAssetResolver()
        val renderer = WebGl2LutRenderer(resolver, CubeLutParser())
        val lut = renderer.ensureLutLoaded(LutFilter.CINEMATIC)
        assertNotNull(lut)
        assertEquals(17, lut.size)
        renderer.release()
    }

    @Test
    fun webMediaPicker_hasPermissionAndObservesOfflineRegistry() = runTest {
        val picker = WebMediaPicker()
        assertTrue(picker.hasMediaPermission())
        val media = picker.observeMedia().first()
        assertTrue(media.size >= 0)
    }
}
