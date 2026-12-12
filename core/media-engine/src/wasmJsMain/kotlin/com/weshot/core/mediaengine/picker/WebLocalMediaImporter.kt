package com.weshot.core.mediaengine.picker

import com.weshot.core.domain.port.LocalMediaImporterPort
import com.weshot.core.domain.port.LocalMediaItem

class WebLocalMediaImporter : LocalMediaImporterPort {
    override suspend fun importLocalMedia(): List<LocalMediaItem> =
        WebMediaRegistry.pickAndRegisterLocalFiles()
}
