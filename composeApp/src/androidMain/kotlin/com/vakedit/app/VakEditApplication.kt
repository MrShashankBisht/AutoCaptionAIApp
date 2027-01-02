package com.vakedit.app

import android.app.Application
import com.vakedit.app.di.initVakEditKoin
import com.vakedit.core.domain.model.AppEnvironmentConfig
import org.koin.android.ext.koin.androidContext

class VakEditApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initVakEditKoin(
            environmentConfig = AppEnvironmentConfig(
                apiBaseUrl = BuildConfig.API_BASE_URL,
                envName = BuildConfig.ENV_NAME,
                appVersionName = VakEditBuildVersion.NAME,
                appVersionCode = BuildConfig.VERSION_CODE.toLong(),
                platformTarget = "android"
            )
        ) {
            androidContext(this@VakEditApplication)
        }
    }
}
