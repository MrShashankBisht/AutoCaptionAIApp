package com.weshot.app

import androidx.compose.ui.window.ComposeUIViewController
import com.weshot.app.di.initWeshotKoin
import com.weshot.app.navigation.WeshotApp
import platform.UIKit.UIViewController

fun MainViewController(isDebugBuild: Boolean = false): UIViewController {
    initWeshotKoin()
    return ComposeUIViewController {
        WeshotApp(isDebugBuild = isDebugBuild)
    }
}
