package com.vakedit.core.domain.port

/**
 * Optional platform file-dialog / browser File System Access importer for Desktop & Web,
 * allowing users to pick arbitrary local video/image/audio files outside mobile gallery APIs.
 */
interface LocalMediaImporterPort {
    suspend fun importLocalMedia(): List<LocalMediaItem>
}
