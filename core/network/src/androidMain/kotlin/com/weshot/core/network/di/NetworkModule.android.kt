package com.weshot.core.network.di

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.weshot.core.domain.port.GoogleSignInPort
import com.weshot.core.network.auth.GoogleOAuthCallbackBus
import com.weshot.core.network.auth.TokenStorage
import kotlinx.coroutines.flow.SharedFlow
import org.koin.core.module.Module
import org.koin.dsl.module

private class SharedPreferencesTokenStorage(
    context: Context
) : TokenStorage {
    private val prefs = context.getSharedPreferences("weshot_cloud_session", Context.MODE_PRIVATE)

    override fun read(key: String): String? = prefs.getString(key, null)

    override fun write(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }
}

private class AndroidGoogleSignInLauncher(
    private val context: Context,
    private val callbackBus: GoogleOAuthCallbackBus
) : GoogleSignInPort {
    override val authCallbackTickets: SharedFlow<Result<String>> = callbackBus.tickets

    override suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit> = runCatching {
        val encodedRedirect = Uri.encode("weshot://auth/callback")
        val url = "${apiBaseUrl.trimEnd('/')}/api/v1/auth/google/start?redirect_uri=$encodedRedirect"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { SharedPreferencesTokenStorage(get()) }
    single<GoogleSignInPort> { AndroidGoogleSignInLauncher(get(), get()) }
}
