package com.weshot.core.network.di

import com.weshot.core.network.auth.TokenStorage
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSUserDefaults

private class IosUserDefaultsTokenStorage : TokenStorage {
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

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { IosUserDefaultsTokenStorage() }
}
