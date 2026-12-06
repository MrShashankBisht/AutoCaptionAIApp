package com.weshot.app

import android.app.Application
import com.weshot.app.di.initWeshotKoin
import org.koin.android.ext.koin.androidContext

class WeshotApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initWeshotKoin {
            androidContext(this@WeshotApplication)
        }
    }
}
