package com.vakedit.core.mediaengine.di

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.LocalMediaImporterPort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateKeyframesUseCase
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.BundledAssetDelegate
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.DesktopAudioExtractor
import com.vakedit.core.mediaengine.export.DesktopVideoExporter
import com.vakedit.core.mediaengine.frame.DesktopFrameExtractor
import com.vakedit.core.mediaengine.lut.DesktopLutProcessor
import com.vakedit.core.mediaengine.picker.DesktopLocalMediaImporter
import com.vakedit.core.mediaengine.picker.DesktopMediaPicker
import com.vakedit.core.mediaengine.player.DesktopVideoPlayer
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
