package com.vakedit.core.database.di

import android.content.Context
import com.vakedit.core.database.DatabaseFactory
import com.vakedit.core.database.preferences.PreferenceKeyValueStorage
import org.koin.core.module.Module
import org.koin.dsl.module

private class AndroidPreferenceKeyValueStorage(
    context: Context
) : PreferenceKeyValueStorage {
    private val prefs = context.applicationContext.getSharedPreferences("vakedit_app_prefs", Context.MODE_PRIVATE)

    override fun read(key: String): String? = prefs.getString(key, null)

    override fun write(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }
}

actual val platformDatabaseModule: Module = module {
    single { DatabaseFactory(get()) }
    single<PreferenceKeyValueStorage> { AndroidPreferenceKeyValueStorage(get()) }
}
