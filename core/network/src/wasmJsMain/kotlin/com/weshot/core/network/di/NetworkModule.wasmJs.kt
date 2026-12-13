package com.weshot.core.network.di

import com.weshot.core.network.auth.TokenStorage
import kotlinx.browser.window
import org.koin.core.module.Module
import org.koin.dsl.module

private class WebLocalStorageTokenStorage : TokenStorage {
    override fun read(key: String): String? = runCatching { window.localStorage.getItem(key) }.getOrNull()

    override fun write(key: String, value: String?) {
        runCatching {
            if (value == null) window.localStorage.removeItem(key)
            else window.localStorage.setItem(key, value)
        }
    }
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { WebLocalStorageTokenStorage() }
}
