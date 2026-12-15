package com.vakedit.app

import androidx.compose.ui.window.ComposeUIViewController
import com.vakedit.app.di.initVakEditKoin
import com.vakedit.app.navigation.VakEditApp
import platform.UIKit.UIViewController

fun MainViewController(isDebugBuild: Boolean = false): UIViewController {
    initVakEditKoin()
    return ComposeUIViewController {
        VakEditApp(isDebugBuild = isDebugBuild)
    }
}
