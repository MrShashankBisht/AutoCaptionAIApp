package com.weshot.core.database.di

import com.weshot.core.database.repository.WebProjectRepository
import com.weshot.core.database.repository.WebTextStyleRepository
import com.weshot.core.database.seed.FirstLaunchSeeder
import com.weshot.core.database.web.IndexedDbProjectStore
import com.weshot.core.database.web.ProjectRecordStore
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.repository.TextStyleRepository
import org.koin.core.module.Module
import org.koin.dsl.module

actual val databaseModule: Module = module {
    single { FirstLaunchSeeder() }
    single<ProjectRecordStore> { IndexedDbProjectStore() }
    single<ProjectRepository> {
        WebProjectRepository(
            store = get(),
            firstLaunchSeeder = get()
        )
    }
    single<TextStyleRepository> {
        WebTextStyleRepository()
    }
}
