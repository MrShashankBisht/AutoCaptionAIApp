package com.vakedit.core.database.di

import com.vakedit.core.database.DatabaseFactory
import org.koin.core.module.Module
import org.koin.dsl.module

actual val platformDatabaseModule: Module = module {
    single { DatabaseFactory(get()) }
}
