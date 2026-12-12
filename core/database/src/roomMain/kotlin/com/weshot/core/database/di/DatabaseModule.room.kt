package com.weshot.core.database.di

import com.weshot.core.database.WeshotDatabase
import com.weshot.core.database.buildWeshotDatabase
import com.weshot.core.database.mapper.ProjectMapper
import com.weshot.core.database.repository.ProjectRepositoryImpl
import com.weshot.core.database.seed.FirstLaunchSeeder
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import org.koin.core.module.Module
import org.koin.dsl.module

expect val platformDatabaseModule: Module

actual val databaseModule: Module = module {
    includes(platformDatabaseModule)

    single { buildWeshotDatabase(get()) }
    single { get<WeshotDatabase>().projectDao() }
    single { FirstLaunchSeeder() }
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
}
