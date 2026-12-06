package com.weshot.core.designsystem.resources

import org.jetbrains.compose.resources.ExperimentalResourceApi
import weshot.core.designsystem.generated.resources.Res

/**
 * Public facade over `:core:designsystem`'s internal `Res` object for reading
 * bundled offline `.cube` LUTs, music/SFX tracks, and the *LIGHTHOUSE* demo clip.
 */
object WeshotBundledResources {

    @OptIn(ExperimentalResourceApi::class)
    suspend fun readBytes(assetPath: String): ByteArray = Res.readBytes(assetPath)

    @OptIn(ExperimentalResourceApi::class)
    fun getUri(assetPath: String): String = Res.getUri(assetPath)
}
