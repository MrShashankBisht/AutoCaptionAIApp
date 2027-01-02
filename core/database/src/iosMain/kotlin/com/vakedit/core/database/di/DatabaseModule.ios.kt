package com.vakedit.core.database.di

import com.vakedit.core.database.DatabaseFactory
import com.vakedit.core.database.preferences.PreferenceKeyValueStorage
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSUserDefaults

private class IosPreferenceKeyValueStorage : PreferenceKeyValueStorage {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun read(key: String): String? = defaults.stringForKey(key)

    override fun write(key: String, value: String?) {
        if (value == null) {
            defaults.removeObjectForKey(key)
        } else {
            defaults.setObject(value, forKey = key)
        }
    }
}

actual val platformDatabaseModule: Module = module {
    single { DatabaseFactory() }
    single<PreferenceKeyValueStorage> { IosPreferenceKeyValueStorage() }
}
