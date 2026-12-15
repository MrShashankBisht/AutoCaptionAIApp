package com.vakedit.core.mediaengine.asset

/**
 * Optional delegate that Phase 6 (`:composeApp`) can register to bridge Compose Multiplatform
 * `Res.readBytes` / `Res.getUri` without introducing a dependency from `:core:media-engine`
 * to `:core:designsystem`.
 */
interface BundledAssetDelegate {
    suspend fun readBytes(assetPath: String): ByteArray?
    suspend fun resolveUri(assetPath: String): String?
}

/**
 * Resolves bundled offline assets (`files/luts/...`, `files/audio/...`, `files/demo/...`)
 * as well as local device URIs (`content://`, `file://`, `ph://`).
 */
expect class OfflineAssetResolver {
    suspend fun readAssetBytes(assetPath: String): ByteArray?
    suspend fun resolveLocalFileUri(assetPath: String): String?
}
