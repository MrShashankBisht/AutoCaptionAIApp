package com.weshot.app

import com.weshot.app.di.initWeshotKoin
import com.weshot.core.domain.model.AppEnvironmentConfig
import com.weshot.core.domain.port.AudioExtractorPort
import com.weshot.core.domain.port.AutoCaptionPort
import com.weshot.core.domain.port.CloudAuthPort
import com.weshot.core.domain.port.CloudSyncPort
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.LocalMediaReaderPort
import com.weshot.core.domain.port.MediaPickerPort
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.repository.TextStyleRepository
import org.koin.mp.KoinPlatform
import kotlin.test.Test
import kotlin.test.assertNotNull

class DesktopKoinDiTest {

    @Test
    fun koinModules_resolveAllDesktopPortsAndRepository() {
        initWeshotKoin()
        val koin = KoinPlatform.getKoin()
        assertNotNull(koin.get<AppEnvironmentConfig>())
        assertNotNull(koin.get<ProjectRepository>())
        assertNotNull(koin.get<TextStyleRepository>())
        assertNotNull(koin.get<CloudAuthPort>())
        assertNotNull(koin.get<CloudSyncPort>())
        assertNotNull(koin.get<AutoCaptionPort>())
        assertNotNull(koin.get<LocalMediaReaderPort>())
        assertNotNull(koin.get<FrameExtractorPort>())
        assertNotNull(koin.get<MediaPickerPort>())
        assertNotNull(koin.get<AudioExtractorPort>())
        val player = koin.get<VideoPlayerPort>()
        assertNotNull(player)
        player.release()
        assertNotNull(koin.get<VideoExporterPort>())
    }
}
