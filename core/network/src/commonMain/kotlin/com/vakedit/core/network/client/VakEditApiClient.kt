package com.vakedit.core.network.client

import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.network.auth.SessionTokenStore
import com.vakedit.core.network.dto.AuthResponseDto
import com.vakedit.core.network.dto.CreateProjectRequestDto
import com.vakedit.core.network.dto.GoogleOAuthStatusResponseDto
import com.vakedit.core.network.dto.GoogleTicketExchangeRequestDto
import com.vakedit.core.network.dto.OAuthLoginRequestDto
import com.vakedit.core.network.dto.PagedProjectsResponseDto
import com.vakedit.core.network.dto.ProblemDetailDto
import com.vakedit.core.network.dto.ProjectResponseDto
import com.vakedit.core.network.dto.RefreshTokenRequestDto
import com.vakedit.core.network.dto.TextStyleResponseDto
import com.vakedit.core.network.dto.TranscriptionJobResponseDto
import com.vakedit.core.network.dto.UpdateProjectRequestDto
import com.vakedit.core.network.dto.UpdateUserProfileRequestDto
import com.vakedit.core.network.dto.UpsertTextStyleRequestDto
import com.vakedit.core.network.dto.UserProfileResponseDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess

class VakEditApiException(
    val statusCode: Int,
    override val message: String,
    val title: String? = null
) : RuntimeException(message)

class VakEditApiClient(
    private val httpClient: HttpClient,
    private val environmentConfig: AppEnvironmentConfig,
    private val tokenStore: SessionTokenStore
) {
    private val baseUrl: String
        get() = environmentConfig.apiBaseUrl.trimEnd('/')

    // region Auth

    suspend fun getGoogleOAuthStatus(): GoogleOAuthStatusResponseDto {
        val response = httpClient.get("$baseUrl/api/v1/auth/google/status")
        return parseOrThrow(response)
    }

    suspend fun completeGoogleTicket(ticket: String): AuthResponseDto {
        val response = httpClient.post("$baseUrl/api/v1/auth/google/complete") {
            contentType(ContentType.Application.Json)
            setBody(GoogleTicketExchangeRequestDto(ticket = ticket))
        }
        return parseOrThrow(response)
    }

    suspend fun loginWithOAuth(
        provider: OAuthProvider,
        token: String,
        isAuthorizationCode: Boolean = false,
        redirectUri: String? = null
    ): AuthResponseDto {
        val response = httpClient.post("$baseUrl/api/v1/auth/oauth/${provider.wireName}") {
            contentType(ContentType.Application.Json)
            setBody(OAuthLoginRequestDto(token = token, isAuthorizationCode = isAuthorizationCode, redirectUri = redirectUri))
        }
        return parseOrThrow(response)
    }

    suspend fun refreshTokens(refreshToken: String): AuthResponseDto {
        val response = httpClient.post("$baseUrl/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequestDto(refreshToken = refreshToken))
        }
        return parseOrThrow(response)
    }

    suspend fun logout(refreshToken: String) {
        val response = httpClient.post("$baseUrl/api/v1/auth/logout") {
            contentType(ContentType.Application.Json)
            setBody(RefreshTokenRequestDto(refreshToken = refreshToken))
        }
        if (!response.status.isSuccess() && response.status != HttpStatusCode.Unauthorized) {
            throw buildApiException(response)
        }
    }

    // endregion

    // region User Profile

    suspend fun getMyProfile(): UserProfileResponseDto =
        executeAuthorized { token ->
            httpClient.get("$baseUrl/api/v1/users/me") {
                bearerAuth(token)
            }
        }

    suspend fun updateMyProfile(request: UpdateUserProfileRequestDto): UserProfileResponseDto =
        executeAuthorized { token ->
            httpClient.patch("$baseUrl/api/v1/users/me") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    suspend fun deleteMyAccount() {
        val response = executeAuthorizedRaw { token ->
            httpClient.delete("$baseUrl/api/v1/users/me") {
                bearerAuth(token)
            }
        }
        if (!response.status.isSuccess() && response.status != HttpStatusCode.NotFound) {
            throw buildApiException(response)
        }
    }

    // endregion

    // region Projects

    suspend fun listProjects(
        page: Int = 0,
        size: Int = 50,
        updatedAfter: String? = null
    ): PagedProjectsResponseDto =
        executeAuthorized { token ->
            httpClient.get("$baseUrl/api/v1/projects") {
                bearerAuth(token)
                parameter("page", page)
                parameter("size", size)
                if (!updatedAfter.isNullOrBlank()) {
                    parameter("updatedAfter", updatedAfter)
                }
            }
        }

    suspend fun getProject(projectId: String): ProjectResponseDto =
        executeAuthorized { token ->
            httpClient.get("$baseUrl/api/v1/projects/$projectId") {
                bearerAuth(token)
            }
        }

    suspend fun createProject(request: CreateProjectRequestDto): ProjectResponseDto =
        executeAuthorized { token ->
            httpClient.post("$baseUrl/api/v1/projects") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    suspend fun updateProject(projectId: String, request: UpdateProjectRequestDto): ProjectResponseDto =
        executeAuthorized { token ->
            httpClient.put("$baseUrl/api/v1/projects/$projectId") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    // endregion

    // region Text Styles

    suspend fun listTextStyles(updatedAfter: String? = null): List<TextStyleResponseDto> =
        executeAuthorized { token ->
            httpClient.get("$baseUrl/api/v1/text-styles") {
                bearerAuth(token)
                if (!updatedAfter.isNullOrBlank()) {
                    parameter("updatedAfter", updatedAfter)
                }
            }
        }

    suspend fun createTextStyle(request: UpsertTextStyleRequestDto): TextStyleResponseDto =
        executeAuthorized { token ->
            httpClient.post("$baseUrl/api/v1/text-styles") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    suspend fun updateTextStyle(id: String, request: UpsertTextStyleRequestDto): TextStyleResponseDto =
        executeAuthorized { token ->
            httpClient.put("$baseUrl/api/v1/text-styles/$id") {
                bearerAuth(token)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }

    suspend fun deleteTextStyle(id: String) {
        val response = executeAuthorizedRaw { token ->
            httpClient.delete("$baseUrl/api/v1/text-styles/$id") {
                bearerAuth(token)
            }
        }
        if (!response.status.isSuccess() && response.status != HttpStatusCode.NotFound) {
            throw buildApiException(response)
        }
    }

    // endregion

    // region Transcriptions

    suspend fun uploadAudioForTranscription(
        audioBytes: ByteArray,
        fileName: String,
        contentType: String,
        projectId: String? = null,
        languageMode: String = "auto",
        captionMode: CloudCaptionMode = CloudCaptionMode.MULTI_LAYER,
        stylePreset: String? = null,
        textStyleId: String? = null
    ): TranscriptionJobResponseDto =
        executeAuthorized { token ->
            httpClient.submitFormWithBinaryData(
                url = "$baseUrl/api/v1/transcriptions/audio",
                formData = formData {
                    append(
                        key = "file",
                        value = audioBytes,
                        headers = Headers.build {
                            append(HttpHeaders.ContentType, contentType)
                            append(HttpHeaders.ContentDisposition, "filename=\"$fileName\"")
                        }
                    )
                    if (!projectId.isNullOrBlank()) append("projectId", projectId)
                    append("languageMode", languageMode)
                    append("captionMode", captionMode.wireName)
                    if (!stylePreset.isNullOrBlank()) append("stylePreset", stylePreset)
                    if (!textStyleId.isNullOrBlank()) append("textStyleId", textStyleId)
                }
            ) {
                bearerAuth(token)
            }
        }

    suspend fun getTranscriptionJob(jobId: String): TranscriptionJobResponseDto =
        executeAuthorized { token ->
            httpClient.get("$baseUrl/api/v1/transcriptions/$jobId") {
                bearerAuth(token)
            }
        }

    // endregion

    private suspend inline fun <reified T> executeAuthorized(
        crossinline block: suspend (accessToken: String) -> HttpResponse
    ): T {
        val response = executeAuthorizedRaw(block)
        return parseOrThrow(response)
    }

    private suspend inline fun executeAuthorizedRaw(
        crossinline block: suspend (accessToken: String) -> HttpResponse
    ): HttpResponse {
        val session = tokenStore.currentSession()
            ?: throw VakEditApiException(401, "Please sign in to access VakEdit Cloud")
        var response = block(session.accessToken)
        if (response.status == HttpStatusCode.Unauthorized) {
            val refreshed = tryRefreshSession(failedAccessToken = session.accessToken)
            if (refreshed != null) {
                response = block(refreshed.accessToken)
            }
        }
        return response
    }

    private suspend fun tryRefreshSession(failedAccessToken: String): AuthSession? {
        return tokenStore.refreshSessionLocked { latest, persist ->
            if (latest == null) {
                return@refreshSessionLocked null
            }
            if (latest.accessToken != failedAccessToken) {
                return@refreshSessionLocked latest
            }
            try {
                val refreshedDto = refreshTokens(latest.refreshToken)
                val nextSession = refreshedDto.toDomain()
                persist(nextSession)
                nextSession
            } catch (ex: VakEditApiException) {
                if (ex.statusCode == 401 || ex.statusCode == 403) {
                    persist(null)
                }
                null
            } catch (_: Throwable) {
                // Keep stored session on transient network/5xx errors so offline/retry continues working.
                null
            }
        }
    }

    private suspend inline fun <reified T> parseOrThrow(response: HttpResponse): T {
        if (response.status.isSuccess()) {
            return response.body()
        }
        throw buildApiException(response)
    }

    private suspend fun buildApiException(response: HttpResponse): VakEditApiException {
        val raw = runCatching { response.bodyAsText() }.getOrDefault("")
        val problem = runCatching { vakeditNetworkJson.decodeFromString<ProblemDetailDto>(raw) }.getOrNull()
        val trimmedRaw = raw.trimStart()
        val isHtmlResponse = trimmedRaw.startsWith("<!DOCTYPE", ignoreCase = true) ||
            trimmedRaw.startsWith("<html", ignoreCase = true)
        val msg = problem?.detail?.takeIf { it.isNotBlank() }
            ?: problem?.title?.takeIf { it.isNotBlank() }
            ?: if (isHtmlResponse) {
                "VakEdit Cloud endpoint unavailable (HTTP ${response.status.value}). Ensure the backend server is deployed."
            } else {
                raw.takeIf { it.isNotBlank() }
                    ?: "Request failed with HTTP ${response.status.value}"
            }
        return VakEditApiException(
            statusCode = response.status.value,
            message = msg,
            title = problem?.title
        )
    }

    private fun HttpRequestBuilder.bearerAuth(token: String) {
        header(HttpHeaders.Authorization, "Bearer $token")
    }
}
