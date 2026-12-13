package com.weshot.core.network.di

import android.content.Context
import com.weshot.core.network.auth.TokenStorage
import org.koin.core.module.Module
import org.koin.dsl.module

private class SharedPreferencesTokenStorage(
    context: Context
) : TokenStorage {
    private val prefs = context.getSharedPreferences("weshot_cloud_session", Context.MODE_PRIVATE)

    override fun read(key: String): String? = prefs.getString(key, null)

    override fun write(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { SharedPreferencesTokenStorage(get()) }
}
