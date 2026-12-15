package com.vakedit.core.mediaengine.di

import com.vakedit.core.domain.port.LocalMediaReaderPort
import com.vakedit.core.mediaengine.asset.OfflineAssetResolver
import com.vakedit.core.mediaengine.lut.CubeLutParser
import org.koin.core.module.Module
import org.koin.dsl.module

expect val platformMediaEngineModule: Module

val mediaEngineModule: Module = module {
    single { CubeLutParser() }
    includes(platformMediaEngineModule)
    single<LocalMediaReaderPort> {
        val resolver = get<OfflineAssetResolver>()
        object : LocalMediaReaderPort {
            override suspend fun readBytes(uri: String): Result<ByteArray> = runCatching {
                resolver.readAssetBytes(uri)
                    ?: error("Unable to read local media bytes for '$uri'")
            }
        }
    }
}
