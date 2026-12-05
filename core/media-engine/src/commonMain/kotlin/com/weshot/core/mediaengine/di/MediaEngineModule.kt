package com.weshot.core.mediaengine.di

import com.weshot.core.mediaengine.lut.CubeLutParser
import org.koin.core.module.Module
import org.koin.dsl.module

expect val platformMediaEngineModule: Module

val mediaEngineModule: Module = module {
    single { CubeLutParser() }
    includes(platformMediaEngineModule)
}
