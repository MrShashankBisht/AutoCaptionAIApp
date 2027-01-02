package com.vakedit.core.network.di

import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.port.AppUpdatePort
import com.vakedit.core.domain.port.AutoCaptionPort
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.network.auth.GoogleOAuthCallbackBus
import com.vakedit.core.network.auth.SessionTokenStore
import com.vakedit.core.network.client.VakEditApiClient
import com.vakedit.core.network.client.createVakEditHttpClient
import com.vakedit.core.network.service.VakEditCloudService
import com.vakedit.core.network.update.PlatformUpdateDelegate
import com.vakedit.core.network.update.VakEditAppUpdateService
import org.koin.core.module.Module
import org.koin.dsl.module

expect val platformNetworkModule: Module

val networkModule: Module = module {
    includes(platformNetworkModule)

    single { GoogleOAuthCallbackBus() }
    single { SessionTokenStore(storage = get()) }
    single { createVakEditHttpClient() }
    single {
        VakEditApiClient(
            httpClient = get(),
            environmentConfig = getOrNull<AppEnvironmentConfig>() ?: AppEnvironmentConfig(),
            tokenStore = get()
        )
    }
    single {
        VakEditCloudService(
            apiClient = get(),
            tokenStore = get(),
            projectRepository = get(),
            textStyleRepository = get(),
            connectivity = get<NetworkConnectivityPort>()
        )
    }
    single {
        VakEditAppUpdateService(
            httpClient = get(),
            environmentConfig = getOrNull<AppEnvironmentConfig>() ?: AppEnvironmentConfig(),
            connectivity = get<NetworkConnectivityPort>(),
            platformDelegate = get<PlatformUpdateDelegate>(),
            appPreferencesPort = getOrNull()
        )
    }
    single<CloudAuthPort> { get<VakEditCloudService>() }
    single<CloudSyncPort> { get<VakEditCloudService>() }
    single<AutoCaptionPort> { get<VakEditCloudService>() }
    single<AppUpdatePort> { get<VakEditAppUpdateService>() }
}
