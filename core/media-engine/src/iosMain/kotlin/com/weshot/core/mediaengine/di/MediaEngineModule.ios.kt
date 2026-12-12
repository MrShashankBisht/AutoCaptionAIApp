package com.weshot.core.mediaengine.di

import com.weshot.core.domain.port.AudioExtractorPort
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.MediaPickerPort
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.mediaengine.asset.BundledAssetDelegate
import com.weshot.core.mediaengine.asset.OfflineAssetResolver
import com.weshot.core.mediaengine.audio.IosAudioExtractor
import com.weshot.core.mediaengine.export.IosVideoExporter
import com.weshot.core.mediaengine.frame.IosFrameExtractor
import com.weshot.core.mediaengine.lut.IosCubeLutBuilder
import com.weshot.core.mediaengine.picker.IosMediaPicker
import com.weshot.core.mediaengine.player.IosVideoPlayer
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformMediaEngineModule: Module = module {
    single {
        OfflineAssetResolver(delegate = getOrNull<BundledAssetDelegate>())
    }
    single {
        IosCubeLutBuilder(
            assetResolver = get(),
            cubeLutParser = get()
        )
    }
    single<FrameExtractorPort> {
        IosFrameExtractor(assetResolver = get())
    }
    single<MediaPickerPort> {
        IosMediaPicker()
    }
    single<AudioExtractorPort> {
        IosAudioExtractor(assetResolver = get())
    }
    factory<VideoPlayerPort> {
        IosVideoPlayer(
            assetResolver = get(),
            lutBuilder = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
    factory<VideoExporterPort> {
        IosVideoExporter(
            assetResolver = get(),
            lutBuilder = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
}
