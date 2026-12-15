package com.vakedit.core.network.auth

import com.vakedit.core.domain.model.AuthSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

interface TokenStorage {
    fun read(key: String): String?
    fun write(key: String, value: String?)
}

class InMemoryTokenStorage : TokenStorage {
    private val map = mutableMapOf<String, String>()
    override fun read(key: String): String? = map[key]
    override fun write(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

@Serializable
private data class StoredSessionPayload(
    val session: AuthSession? = null,
    val lastProjectSyncIso: String? = null
)

class SessionTokenStore(
    private val storage: TokenStorage,
    private val json: Json = defaultJson
) {
    private val mutex = Mutex()
    private val _sessionState = MutableStateFlow<AuthSession?>(loadPayload().session)
    val sessionState: StateFlow<AuthSession?> = _sessionState.asStateFlow()

    fun currentSession(): AuthSession? = _sessionState.value

    fun getLastProjectSyncIso(): String? = loadPayload().lastProjectSyncIso

    suspend fun saveSession(session: AuthSession?) {
        mutex.withLock {
            val current = loadPayload()
            val updated = current.copy(session = session)
            savePayload(updated)
            _sessionState.value = session
        }
    }

    suspend fun updateUserProfile(user: com.vakedit.core.domain.model.CloudUserProfile) {
        mutex.withLock {
            val current = loadPayload()
            val existingSession = current.session ?: return
            val updatedSession = existingSession.copy(user = user)
            savePayload(current.copy(session = updatedSession))
            _sessionState.value = updatedSession
        }
    }

    suspend fun setLastProjectSyncIso(iso: String?) {
        mutex.withLock {
            val current = loadPayload()
            savePayload(current.copy(lastProjectSyncIso = iso))
        }
    }

    suspend fun clearAll() {
        mutex.withLock {
            storage.write(STORAGE_KEY, null)
            _sessionState.value = null
        }
    }

    suspend fun <T> withRefreshLock(block: suspend () -> T): T = mutex.withLock { block() }

    /**
     * Atomically performs a token refresh and persists or clears the resulting session
     * under the same lock so concurrent 401 responses cannot replay an already-rotated
     * refresh token.
     */
    suspend fun refreshSessionLocked(
        block: suspend (currentSession: AuthSession?, persist: (AuthSession?) -> Unit) -> AuthSession?
    ): AuthSession? = mutex.withLock {
        val current = loadPayload()
        block(current.session) { nextSession ->
            if (nextSession == null) {
                storage.write(STORAGE_KEY, null)
                _sessionState.value = null
            } else {
                savePayload(current.copy(session = nextSession))
                _sessionState.value = nextSession
            }
        }
    }

    private fun loadPayload(): StoredSessionPayload {
        val raw = storage.read(STORAGE_KEY) ?: return StoredSessionPayload()
        return runCatching { json.decodeFromString<StoredSessionPayload>(raw) }
            .getOrDefault(StoredSessionPayload())
    }

    private fun savePayload(payload: StoredSessionPayload) {
        if (payload.session == null && payload.lastProjectSyncIso == null) {
            storage.write(STORAGE_KEY, null)
        } else {
            storage.write(STORAGE_KEY, json.encodeToString(payload))
        }
    }

    companion object {
        private const val STORAGE_KEY = "vakedit_auth_session_v1"
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
