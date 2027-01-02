package com.vakedit.core.database.preferences

import com.vakedit.core.domain.model.AppPreferences
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.port.AppPreferencesPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface PreferenceKeyValueStorage {
    fun read(key: String): String?
    fun write(key: String, value: String?)
}

class InMemoryPreferenceKeyValueStorage : PreferenceKeyValueStorage {
    private val map = mutableMapOf<String, String>()
    override fun read(key: String): String? = map[key]
    override fun write(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

class AppPreferencesRepository(
    private val storage: PreferenceKeyValueStorage,
    private val json: Json = defaultJson
) : AppPreferencesPort {

    private val mutex = Mutex()
    private val _preferences = MutableStateFlow(load())
    override val preferences: StateFlow<AppPreferences> = _preferences.asStateFlow()

    override suspend fun markOnboardingSeen() {
        update { it.copy(hasSeenOnboarding = true) }
    }

    override suspend fun setDefaultAspectRatio(aspectRatio: AspectRatio) {
        update { it.copy(defaultAspectRatio = aspectRatio) }
    }

    override suspend fun setAutoSaveEnabled(enabled: Boolean) {
        update { it.copy(autoSaveEnabled = enabled) }
    }

    override suspend fun setMagneticSnapDefault(enabled: Boolean) {
        update { it.copy(magneticSnapDefault = enabled) }
    }

    override suspend fun setHomeBannerDismissed(dismissed: Boolean) {
        update { it.copy(isHomeBannerDismissed = dismissed) }
    }

    override suspend fun setProjectGridMode(isGrid: Boolean) {
        update { it.copy(isProjectGridMode = isGrid) }
    }

    override suspend fun setAutoCheckUpdates(enabled: Boolean) {
        update { it.copy(autoCheckUpdates = enabled) }
    }

    override suspend fun setSkippedUpdateVersionCode(versionCode: Long) {
        update { it.copy(skippedUpdateVersionCode = versionCode) }
    }

    override suspend fun setLastUpdateCheckEpochMs(epochMs: Long) {
        update { it.copy(lastUpdateCheckEpochMs = epochMs) }
    }

    private suspend fun update(transform: (AppPreferences) -> AppPreferences) {
        mutex.withLock {
            val next = transform(_preferences.value)
            storage.write(STORAGE_KEY, json.encodeToString(next))
            _preferences.value = next
        }
    }

    private fun load(): AppPreferences {
        val raw = storage.read(STORAGE_KEY) ?: return AppPreferences()
        return runCatching { json.decodeFromString<AppPreferences>(raw) }.getOrDefault(AppPreferences())
    }

    companion object {
        private const val STORAGE_KEY = "vakedit_app_preferences_v1"
        val defaultJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
