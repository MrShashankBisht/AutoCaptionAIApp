package com.vakedit.core.network.auth

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Process-wide bus bridging OS OAuth2 redirect callbacks (`vakedit://auth/callback?ticket=...`,
 * desktop loopback callbacks, or web query redirects) to [com.vakedit.core.domain.port.GoogleSignInPort].
 *
 * Backed by a buffered [Channel] so cold-start deep links emitted before a ViewModel subscribes
 * are queued and delivered once rather than dropped.
 */
class GoogleOAuthCallbackBus {
    private val _tickets = Channel<Result<String>>(Channel.BUFFERED)
    val tickets: Flow<Result<String>> = _tickets.receiveAsFlow()

    fun emitTicket(ticket: String) {
        _tickets.trySend(Result.success(ticket))
    }

    fun emitError(message: String) {
        _tickets.trySend(Result.failure(IllegalStateException(message)))
    }
}
