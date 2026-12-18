package com.vakedit.core.mediaengine.di

import com.vakedit.core.domain.port.AudioExtractorPort
import com.vakedit.core.domain.port.FrameExtractorPort
import com.vakedit.core.domain.port.MediaPickerPort
import com.vakedit.core.domain.port.VideoExporterPort
import com.vakedit.core.domain.port.VideoPlayerPort
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.vakedit.core.mediaengine.asset.BundledAssetDelegate
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.audio.AndroidAudioExtractor
import com.vakedit.core.mediaengine.export.AndroidVideoExporter
import com.vakedit.core.mediaengine.frame.AndroidFrameExtractor
import com.vakedit.core.mediaengine.lut.AndroidLutEffectFactory
import com.vakedit.core.mediaengine.picker.AndroidMediaPicker
import com.vakedit.core.mediaengine.player.AndroidVideoPlayer
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformMediaEngineModule: Module = module {
    single {
        OfflineAssetResolver(
            context = get(),
            delegate = getOrNull<BundledAssetDelegate>()
        )
    }
    single {
        AndroidLutEffectFactory(
            assetResolver = get(),
            cubeLutParser = get()
        )
    }
    single<FrameExtractorPort> {
        AndroidFrameExtractor(
            context = get(),
            assetResolver = get()
        )
    }
    single<MediaPickerPort> {
        AndroidMediaPicker(context = get())
    }
    single<AudioExtractorPort> {
        AndroidAudioExtractor(
            context = get(),
            assetResolver = get()
        )
    }
    factory<VideoPlayerPort> {
        AndroidVideoPlayer(
            context = get(),
            assetResolver = get(),
            lutEffectFactory = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
    factory<VideoExporterPort> {
        AndroidVideoExporter(
            context = get(),
            assetResolver = get(),
            lutEffectFactory = get(),
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
}
