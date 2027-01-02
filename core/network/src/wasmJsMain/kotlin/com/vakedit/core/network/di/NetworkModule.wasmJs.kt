package com.vakedit.core.network.di

import com.vakedit.core.domain.port.GoogleSignInPort
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.network.auth.GoogleOAuthCallbackBus
import com.vakedit.core.network.auth.TokenStorage
import com.vakedit.core.network.update.PlatformUpdateDelegate
import com.vakedit.core.network.update.WebPlatformUpdateDelegate
import kotlinx.browser.window
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.core.module.Module
import org.koin.dsl.module

private external fun encodeURIComponent(str: String): String = definedExternally
private external fun decodeURIComponent(str: String): String = definedExternally

private class WebLocalStorageTokenStorage : TokenStorage {
    override fun read(key: String): String? = runCatching { window.localStorage.getItem(key) }.getOrNull()

    override fun write(key: String, value: String?) {
        runCatching {
            if (value == null) window.localStorage.removeItem(key)
            else window.localStorage.setItem(key, value)
        }
    }
}

private class WebGoogleSignInLauncher(
    private val callbackBus: GoogleOAuthCallbackBus
) : GoogleSignInPort {
    override val authCallbackTickets: Flow<Result<String>> = callbackBus.tickets

    init {
        val search = runCatching { window.location.search }.getOrDefault("")
        if (search.startsWith("?") && search.length > 1) {
            val params = search.substring(1).split('&').mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else decodeURIComponent(part.substring(0, idx)) to decodeURIComponent(part.substring(idx + 1))
            }.toMap()
            val ticket = params["ticket"]
            val err = params["error"]
            if (!ticket.isNullOrBlank()) {
                callbackBus.emitTicket(ticket)
                runCatching { window.history.replaceState(null, "", window.location.pathname) }
            } else if (!err.isNullOrBlank()) {
                callbackBus.emitError(err)
                runCatching { window.history.replaceState(null, "", window.location.pathname) }
            }
        }
    }

    override suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit> = runCatching {
        val redirectUri = window.location.origin + window.location.pathname
        val startUrl = "${apiBaseUrl.trimEnd('/')}/api/v1/auth/google/start?redirect_uri=${encodeURIComponent(redirectUri)}"
        window.location.assign(startUrl)
    }
}

private class WebNetworkConnectivityMonitor : NetworkConnectivityPort {
    private val _isOnline = MutableStateFlow(runCatching { window.navigator.onLine }.getOrDefault(true))
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    init {
        runCatching {
            window.addEventListener("online") { _isOnline.value = true }
            window.addEventListener("offline") { _isOnline.value = false }
        }
    }
}

actual val platformNetworkModule: Module = module {
    single<TokenStorage> { WebLocalStorageTokenStorage() }
    single<GoogleSignInPort> { WebGoogleSignInLauncher(get()) }
    single<NetworkConnectivityPort> { WebNetworkConnectivityMonitor() }
    single<PlatformUpdateDelegate> { WebPlatformUpdateDelegate() }
}
