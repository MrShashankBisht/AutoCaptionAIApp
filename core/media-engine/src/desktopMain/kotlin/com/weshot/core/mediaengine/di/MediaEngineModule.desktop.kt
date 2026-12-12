package com.weshot.core.mediaengine.di

import com.weshot.core.domain.port.AudioExtractorPort
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.LocalMediaImporterPort
import com.weshot.core.domain.port.MediaPickerPort
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.usecase.EvaluateKeyframesUseCase
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.mediaengine.asset.BundledAssetDelegate
import com.weshot.core.mediaengine.asset.OfflineAssetResolver
import com.weshot.core.mediaengine.audio.DesktopAudioExtractor
import com.weshot.core.mediaengine.export.DesktopVideoExporter
import com.weshot.core.mediaengine.frame.DesktopFrameExtractor
import com.weshot.core.mediaengine.lut.DesktopLutProcessor
import com.weshot.core.mediaengine.picker.DesktopLocalMediaImporter
import com.weshot.core.mediaengine.picker.DesktopMediaPicker
import com.weshot.core.mediaengine.player.DesktopVideoPlayer
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformMediaEngineModule: Module = module {
    single {
        OfflineAssetResolver(
            delegate = getOrNull<BundledAssetDelegate>()
        )
    }
    single {
        DesktopLutProcessor(
            assetResolver = get(),
            cubeLutParser = get()
        )
    }
    single<FrameExtractorPort> {
        DesktopFrameExtractor(assetResolver = get())
    }
    single {
        DesktopMediaPicker()
    }
    single<MediaPickerPort> {
        get<DesktopMediaPicker>()
    }
    single<LocalMediaImporterPort> {
        DesktopLocalMediaImporter(mediaPicker = get())
    }
    single<AudioExtractorPort> {
        DesktopAudioExtractor(assetResolver = get())
    }
    factory<VideoPlayerPort> {
        DesktopVideoPlayer(
            assetResolver = get(),
            lutProcessor = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
    factory<VideoExporterPort> {
        DesktopVideoExporter(
            assetResolver = get(),
            lutProcessor = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase(),
            evaluateKeyframes = getOrNull<EvaluateKeyframesUseCase>() ?: EvaluateKeyframesUseCase()
        )
    }
}
