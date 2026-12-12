package com.weshot.core.mediaengine.di

import com.weshot.core.domain.port.AudioExtractorPort
import com.weshot.core.domain.port.FrameExtractorPort
import com.weshot.core.domain.port.MediaPickerPort
import com.weshot.core.domain.port.VideoExporterPort
import com.weshot.core.domain.port.VideoPlayerPort
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import com.weshot.core.mediaengine.asset.BundledAssetDelegate
import com.weshot.core.mediaengine.asset.OfflineAssetResolver
import com.weshot.core.mediaengine.audio.AndroidAudioExtractor
import com.weshot.core.mediaengine.export.AndroidVideoExporter
import com.weshot.core.mediaengine.frame.AndroidFrameExtractor
import com.weshot.core.mediaengine.lut.AndroidLutEffectFactory
import com.weshot.core.mediaengine.picker.AndroidMediaPicker
import com.weshot.core.mediaengine.player.AndroidVideoPlayer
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
