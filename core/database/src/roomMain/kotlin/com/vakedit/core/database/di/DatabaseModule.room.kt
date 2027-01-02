package com.vakedit.core.database.di

import com.vakedit.core.database.VakEditDatabase
import com.vakedit.core.database.buildVakEditDatabase
import com.vakedit.core.database.mapper.ProjectMapper
import com.vakedit.core.database.preferences.AppPreferencesRepository
import com.vakedit.core.database.repository.ProjectFolderRepositoryImpl
import com.vakedit.core.database.repository.ProjectRepositoryImpl
import com.vakedit.core.database.repository.ProjectSnapshotRepositoryImpl
import com.vakedit.core.database.repository.TextStyleRepositoryImpl
import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.domain.port.AppPreferencesPort
import com.vakedit.core.domain.repository.ProjectFolderRepository
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.ProjectSnapshotRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import org.koin.core.module.Module
import org.koin.dsl.module

expect val platformDatabaseModule: Module

actual val databaseModule: Module = module {
    includes(platformDatabaseModule)

    single { buildVakEditDatabase(get()) }
    single { get<VakEditDatabase>().projectDao() }
    single { get<VakEditDatabase>().projectFolderDao() }
    single { get<VakEditDatabase>().savedTextStyleDao() }
    single { get<VakEditDatabase>().projectSnapshotDao() }
    single { FirstLaunchSeeder() }
    single<AppPreferencesPort> { AppPreferencesRepository(storage = get()) }
    single {
        ProjectMapper(
            evaluateSpeedCurve = getOrNull<EvaluateSpeedCurveUseCase>() ?: EvaluateSpeedCurveUseCase()
        )
    }
    single<ProjectRepository> {
        ProjectRepositoryImpl(
            projectDao = get(),
            mapper = get(),
            firstLaunchSeeder = get()
        )
    }
    single<ProjectFolderRepository> {
        ProjectFolderRepositoryImpl(
            folderDao = get(),
            projectDao = get(),
            mapper = get()
        )
    }
    single<TextStyleRepository> {
        TextStyleRepositoryImpl(dao = get())
    }
    single<ProjectSnapshotRepository> {
        ProjectSnapshotRepositoryImpl(dao = get())
    }
}
