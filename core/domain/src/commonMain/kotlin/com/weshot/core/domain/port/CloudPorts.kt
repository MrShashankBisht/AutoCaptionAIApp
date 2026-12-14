package com.weshot.core.domain.port

import com.weshot.core.domain.model.AuthSession
import com.weshot.core.domain.model.CloudCaptionMode
import com.weshot.core.domain.model.CloudSyncSummary
import com.weshot.core.domain.model.CloudTranscriptionJob
import com.weshot.core.domain.model.CloudUserProfile
import com.weshot.core.domain.model.OAuthProvider
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface LocalMediaReaderPort {
    suspend fun readBytes(uri: String): Result<ByteArray>
}

data class GoogleOAuthStatus(
    val enabled: Boolean,
    val message: String? = null
)

interface GoogleSignInPort {
    val authCallbackTickets: SharedFlow<Result<String>>
    suspend fun launchGoogleSignIn(apiBaseUrl: String): Result<Unit>
}

interface CloudAuthPort {
    val sessionState: StateFlow<AuthSession?>

    suspend fun restoreSession(): AuthSession?

    suspend fun checkGoogleOAuthStatus(): Result<GoogleOAuthStatus> =
        Result.success(GoogleOAuthStatus(enabled = true))

    suspend fun completeGoogleTicket(ticket: String): Result<AuthSession> =
        Result.failure(UnsupportedOperationException("Google ticket exchange unavailable"))

    suspend fun loginWithOAuth(
        provider: OAuthProvider,
        token: String,
        isAuthorizationCode: Boolean = false,
        redirectUri: String? = null
    ): Result<AuthSession>

    suspend fun refreshProfile(): Result<CloudUserProfile>

    suspend fun updateProfile(
        displayName: String? = null,
        avatarUrl: String? = null,
        bio: String? = null
    ): Result<CloudUserProfile>

    suspend fun logout(): Result<Unit>
}

interface CloudSyncPort {
    suspend fun syncAll(): Result<CloudSyncSummary>
    suspend fun syncTextStyles(): Result<Int>
}

interface AutoCaptionPort {
    suspend fun generateCaptionsFromAudio(
        audioBytes: ByteArray,
        fileName: String,
        contentType: String,
        projectId: String? = null,
        languageMode: String = "auto",
        captionMode: CloudCaptionMode = CloudCaptionMode.MULTI_LAYER,
        stylePreset: String? = null,
        textStyleId: String? = null,
        onStatusUpdate: (String) -> Unit = {}
    ): Result<CloudTranscriptionJob>
}
