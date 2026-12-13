package com.weshot.app

import android.app.Application
import com.weshot.app.di.initWeshotKoin
import com.weshot.core.domain.model.AppEnvironmentConfig
import org.koin.android.ext.koin.androidContext

class WeshotApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initWeshotKoin(
            environmentConfig = AppEnvironmentConfig(
                apiBaseUrl = BuildConfig.API_BASE_URL,
                envName = BuildConfig.ENV_NAME
            )
        ) {
            androidContext(this@WeshotApplication)
        }
    }
}
