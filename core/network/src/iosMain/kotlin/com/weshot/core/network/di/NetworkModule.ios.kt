package com.weshot.core.network.di

import com.weshot.core.domain.port.GoogleSignInPort
import com.weshot.core.domain.port.NetworkConnectivityPort
import com.weshot.core.network.auth.GoogleOAuthCallbackBus
import com.weshot.core.network.auth.TokenStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.module.Module
import org.koin.dsl.module
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.UIKit.UIApplication

private class IosUserDefaultsTokenStorage : TokenStorage {
    private val defaults = NSUserDefaults.standardUserDefaults

    override fun read(key: String): String? = defaults.stringForKey(key)

    override fun write(key: String, value: String?) {
        if (value == null) {
            defaults.removeObjectForKey(key)
        } else {
            defaults.setObject(value, forKey = key)
        }
    }
}

private class IosGoogleSignInLauncher(
    private val callbackBus: GoogleOAuthCallbackBus
) : GoogleSignInPort {
    override val authCallbackTickets: SharedFlow<Result<String>> = callbackBus.tickets

    override suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit> = runCatching {
        val rawRedirect = "weshot://auth/callback" as NSString
        val encoded = rawRedirect.stringByAddingPercentEncodingWithAllowedCharacters(
            NSCharacterSet.URLQueryAllowedCharacterSet
        ) ?: "weshot://auth/callback"
        val url = NSURL.URLWithString("${apiBaseUrl.trimEnd('/')}/api/v1/auth/google/start?redirect_uri=$encoded")
            ?: error("Invalid Google Sign-In URL")
        UIApplication.sharedApplication.openURL(url, emptyMap<Any?, Any?>(), null)
    }
}

private class IosNetworkConnectivityMonitor : NetworkConnectivityPort {
    private val _isOnline = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { IosUserDefaultsTokenStorage() }
    single<GoogleSignInPort> { IosGoogleSignInLauncher(get()) }
    single<NetworkConnectivityPort> { IosNetworkConnectivityMonitor() }
}
