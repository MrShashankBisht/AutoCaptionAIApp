package com.vakedit.core.database.di

import com.vakedit.core.database.DatabaseFactory
import com.vakedit.core.database.preferences.PreferenceKeyValueStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

@Serializable
private data class DesktopPrefsMap(val entries: Map<String, String> = emptyMap())

private class DesktopFilePreferenceStorage : PreferenceKeyValueStorage {
    private val json = Json { ignoreUnknownKeys = true }
    private val file: File by lazy {
        val dir = DatabaseFactory.resolveVakEditAppDataDir().apply { mkdirs() }
        File(dir, "vakedit_app_prefs.json")
    }

    override fun read(key: String): String? = load().entries[key]

    override fun write(key: String, value: String?) {
        val entries = load().entries.toMutableMap()
        if (value == null) entries.remove(key) else entries[key] = value
        runCatching {
            file.writeText(json.encodeToString(DesktopPrefsMap(entries)))
        }
    }

    private fun load(): DesktopPrefsMap {
        if (!file.isFile) return DesktopPrefsMap()
        return runCatching { json.decodeFromString<DesktopPrefsMap>(file.readText()) }
            .getOrDefault(DesktopPrefsMap())
    }
}

actual val platformDatabaseModule: Module = module {
    single { DatabaseFactory() }
    single<PreferenceKeyValueStorage> { DesktopFilePreferenceStorage() }
}
