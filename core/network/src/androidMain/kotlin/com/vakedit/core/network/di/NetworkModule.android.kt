package com.vakedit.core.network.di

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.port.GoogleSignInPort
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.network.auth.GoogleOAuthCallbackBus
import com.vakedit.core.network.auth.TokenStorage
import com.vakedit.core.network.update.AndroidPlatformUpdateDelegate
import com.vakedit.core.network.update.PlatformUpdateDelegate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.module.Module
import org.koin.dsl.module

private class SharedPreferencesTokenStorage(
    context: Context
) : TokenStorage {
    private val prefs = context.getSharedPreferences("vakedit_cloud_session", Context.MODE_PRIVATE)

    override fun read(key: String): String? = prefs.getString(key, null)

    override fun write(key: String, value: String?) {
        val editor = prefs.edit()
        if (value == null) editor.remove(key) else editor.putString(key, value)
        editor.apply()
    }
}

private class AndroidGoogleSignInLauncher(
    private val context: Context,
    private val callbackBus: GoogleOAuthCallbackBus,
    private val environmentConfig: AppEnvironmentConfig
) : GoogleSignInPort {
    override val authCallbackTickets: Flow<Result<String>> = callbackBus.tickets

    override suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit> = runCatching {
        val callbackPath = if (environmentConfig.envName == "production") {
            "/callback"
        } else {
            "/callback/${environmentConfig.envName}"
        }
        val encodedRedirect = Uri.encode("vakedit://auth$callbackPath")
        val url = "${apiBaseUrl.trimEnd('/')}/api/v1/auth/google/start?redirect_uri=$encodedRedirect"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

private class AndroidNetworkConnectivityMonitor(
    context: Context
) : NetworkConnectivityPort {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentOnline())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isOnline.value = checkCurrentOnline()
                }

                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    _isOnline.value = hasValidatedInternet(capabilities)
                }

                override fun onLost(network: Network) {
                    _isOnline.value = checkCurrentOnline()
                }

                override fun onUnavailable() {
                    _isOnline.value = false
                }
            })
        }
    }

    private fun checkCurrentOnline(): Boolean {
        val cm = connectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return hasValidatedInternet(caps)
    }

    private fun hasValidatedInternet(caps: NetworkCapabilities): Boolean =
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { SharedPreferencesTokenStorage(get()) }
    single<GoogleSignInPort> {
        AndroidGoogleSignInLauncher(
            context = get(),
            callbackBus = get(),
            environmentConfig = getOrNull<AppEnvironmentConfig>() ?: AppEnvironmentConfig()
        )
    }
    single<NetworkConnectivityPort> { AndroidNetworkConnectivityMonitor(get()) }
    single<PlatformUpdateDelegate> {
        AndroidPlatformUpdateDelegate(
            context = get(),
            environmentConfig = getOrNull<AppEnvironmentConfig>() ?: AppEnvironmentConfig()
        )
    }
}
