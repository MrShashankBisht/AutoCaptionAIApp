package com.weshot.core.network.di

import com.weshot.core.network.auth.TokenStorage
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.core.module.Module
import org.koin.dsl.module
import java.io.File

@Serializable
private data class DesktopTokenMap(val entries: Map<String, String> = emptyMap())

private class DesktopFileTokenStorage : TokenStorage {
    private val json = Json { ignoreUnknownKeys = true }
    private val storeFile: File by lazy {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val home = System.getProperty("user.home").orEmpty().ifBlank { "." }
        val dir = when {
            os.contains("mac") -> File(home, "Library/Application Support/WESHOT")
            os.contains("win") -> File(System.getenv("APPDATA")?.takeIf { it.isNotBlank() } ?: "$home/AppData/Roaming", "WESHOT")
            else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "WESHOT")
        }
        dir.mkdirs()
        File(dir, "weshot_cloud_session.json")
    }

    override fun read(key: String): String? = load().entries[key]

    override fun write(key: String, value: String?) {
        val current = load().entries.toMutableMap()
        if (value == null) current.remove(key) else current[key] = value
        runCatching {
            storeFile.writeText(json.encodeToString(DesktopTokenMap(current)))
        }
    }

    private fun load(): DesktopTokenMap {
        if (!storeFile.isFile) return DesktopTokenMap()
        return runCatching {
            json.decodeFromString<DesktopTokenMap>(storeFile.readText())
        }.getOrDefault(DesktopTokenMap())
    }
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { DesktopFileTokenStorage() }
}
