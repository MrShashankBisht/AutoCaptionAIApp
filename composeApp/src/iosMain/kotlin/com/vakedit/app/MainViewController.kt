package com.vakedit.app

import androidx.compose.ui.window.ComposeUIViewController
import com.vakedit.app.di.initVakEditKoin
import com.vakedit.app.navigation.VakEditApp
import com.vakedit.core.domain.model.AppEnvironmentConfig
import platform.UIKit.UIViewController

fun MainViewController(isDebugBuild: Boolean = false): UIViewController {
    initVakEditKoin(
        environmentConfig = AppEnvironmentConfig(
            appVersionName = VakEditBuildVersion.NAME,
            appVersionCode = VakEditBuildVersion.CODE,
            platformTarget = "ios"
        )
    )
    return ComposeUIViewController {
        VakEditApp(isDebugBuild = isDebugBuild)
    }
}
