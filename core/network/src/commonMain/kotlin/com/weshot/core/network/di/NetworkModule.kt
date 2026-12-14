package com.weshot.core.network.di

import com.weshot.core.domain.model.AppEnvironmentConfig
import com.weshot.core.domain.port.AutoCaptionPort
import com.weshot.core.domain.port.CloudAuthPort
import com.weshot.core.domain.port.CloudSyncPort
import com.weshot.core.domain.port.NetworkConnectivityPort
import com.weshot.core.network.auth.GoogleOAuthCallbackBus
import com.weshot.core.network.auth.SessionTokenStore
import com.weshot.core.network.client.WeshotApiClient
import com.weshot.core.network.client.createWeshotHttpClient
import com.weshot.core.network.service.WeshotCloudService
import org.koin.core.module.Module
import org.koin.dsl.module

expect val platformNetworkModule: Module

val networkModule: Module = module {
    includes(platformNetworkModule)

    single { GoogleOAuthCallbackBus() }
    single { SessionTokenStore(storage = get()) }
    single { createWeshotHttpClient() }
    single {
        WeshotApiClient(
            httpClient = get(),
            environmentConfig = getOrNull<AppEnvironmentConfig>() ?: AppEnvironmentConfig(),
            tokenStore = get()
        )
    }
    single {
        WeshotCloudService(
            apiClient = get(),
            tokenStore = get(),
            projectRepository = get(),
            textStyleRepository = get(),
            connectivity = get<NetworkConnectivityPort>()
        )
    }
    single<CloudAuthPort> { get<WeshotCloudService>() }
    single<CloudSyncPort> { get<WeshotCloudService>() }
    single<AutoCaptionPort> { get<WeshotCloudService>() }
}
