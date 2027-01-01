package com.vakedit.core.database.di

import com.vakedit.core.database.preferences.AppPreferencesRepository
import com.vakedit.core.database.preferences.PreferenceKeyValueStorage
import com.vakedit.core.database.repository.WebProjectFolderRepository
import com.vakedit.core.database.repository.WebProjectRepository
import com.vakedit.core.database.repository.WebProjectSnapshotRepository
import com.vakedit.core.database.repository.WebTextStyleRepository
import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.database.web.IndexedDbProjectStore
import com.vakedit.core.database.web.ProjectRecordStore
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.repository.ProjectFolderRepository
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import kotlinx.browser.window
import org.koin.core.module.Module
import org.koin.dsl.module

private class WebLocalPreferenceStorage : PreferenceKeyValueStorage {
    private val memoryFallback = mutableMapOf<String, String>()

    override fun read(key: String): String? =
        runCatching { window.localStorage.getItem(key) }.getOrElse { memoryFallback[key] }

    override fun write(key: String, value: String?) {
        runCatching {
            if (value == null) window.localStorage.removeItem(key)
            else window.localStorage.setItem(key, value)
        }.onFailure {
            if (value == null) memoryFallback.remove(key) else memoryFallback[key] = value
        }
    }
}

actual val databaseModule: Module = module {
    single { FirstLaunchSeeder() }
    single<PreferenceKeyValueStorage> { WebLocalPreferenceStorage() }
    single<AppPreferencesPort> { AppPreferencesRepository(storage = get()) }
    single<ProjectRecordStore> { IndexedDbProjectStore() }
    single<ProjectRepository> {
        WebProjectRepository(
            store = get(),
            firstLaunchSeeder = get()
        )
    }
    single<ProjectFolderRepository> {
        WebProjectFolderRepository(
            storage = get(),
            projectRepository = get()
        )
    }
    single<TextStyleRepository> {
        WebTextStyleRepository()
    }
    single<ProjectSnapshotRepository> {
        WebProjectSnapshotRepository()
    }
}
