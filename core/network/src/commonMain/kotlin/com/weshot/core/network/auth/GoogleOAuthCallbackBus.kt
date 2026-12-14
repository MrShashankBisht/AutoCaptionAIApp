package com.weshot.core.network.auth

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Process-wide bus bridging OS OAuth2 redirect callbacks (`weshot://auth/callback?ticket=...`,
 * desktop loopback callbacks, or web query redirects) to [com.weshot.core.domain.port.GoogleSignInPort].
 */
class GoogleOAuthCallbackBus {
    private val _tickets = MutableSharedFlow<Result<String>>(extraBufferCapacity = 8)
    val tickets: SharedFlow<Result<String>> = _tickets.asSharedFlow()

    fun emitTicket(ticket: String) {
        _tickets.tryEmit(Result.success(ticket))
    }

    fun emitError(message: String) {
        _tickets.tryEmit(Result.failure(IllegalStateException(message)))
    }
}
