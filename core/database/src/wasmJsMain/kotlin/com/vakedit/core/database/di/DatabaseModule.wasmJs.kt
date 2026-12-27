package com.vakedit.core.database.di

import com.vakedit.core.database.repository.WebProjectRepository
import com.vakedit.core.database.repository.WebProjectSnapshotRepository
import com.vakedit.core.database.repository.WebTextStyleRepository
import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.database.web.IndexedDbProjectStore
import com.vakedit.core.database.web.ProjectRecordStore
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import com.vakedit.core.domain.repository.TextStyleRepository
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
    single<ProjectSnapshotRepository> {
        WebProjectSnapshotRepository()
    }
}
