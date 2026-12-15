package com.vakedit.app

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.vakedit.app.navigation.VakEditApp
import com.vakedit.core.network.auth.GoogleOAuthCallbackBus
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {

    private val googleOAuthCallbackBus: GoogleOAuthCallbackBus by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        if (savedInstanceState == null) {
            handleOAuthIntent(intent)
        }
        val isDebugBuild = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        setContent {
            VakEditApp(isDebugBuild = isDebugBuild)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (uri.scheme == "vakedit" && uri.host == "auth") {
            val ticket = uri.getQueryParameter("ticket")
            val error = uri.getQueryParameter("error")
            when {
                !ticket.isNullOrBlank() -> googleOAuthCallbackBus.emitTicket(ticket)
                !error.isNullOrBlank() -> googleOAuthCallbackBus.emitError(error)
                else -> googleOAuthCallbackBus.emitError("Google sign-in did not return a login ticket")
            }
        }
    }
}
