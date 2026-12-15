package com.vakedit.core.mediaengine.di

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.BundledAssetDelegate
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.IosAudioExtractor
import com.vakedit.core.mediaengine.export.IosVideoExporter
import com.vakedit.core.mediaengine.frame.IosFrameExtractor
import com.vakedit.core.mediaengine.lut.IosCubeLutBuilder
import com.vakedit.core.mediaengine.picker.IosMediaPicker
import com.vakedit.core.mediaengine.player.IosVideoPlayer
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
