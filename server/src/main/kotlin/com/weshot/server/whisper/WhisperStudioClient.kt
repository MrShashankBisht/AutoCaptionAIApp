package com.weshot.server.whisper

import com.weshot.server.exception.WhisperIntegrationException
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.ByteArrayResource
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.client.SimpleClientHttpRequestFactory
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

interface WhisperStudioClient {
    fun uploadAudio(
        audioBytes: ByteArray,
        filename: String,
        contentType: String?,
        projectId: UUID? = null
    ): WhisperMediaUploadResponse

    fun createTranscriptionJob(
        mediaFileId: UUID,
        languageMode: String = "auto",
        idempotencyKey: String? = null
    ): WhisperJobResponse

    fun getTranscriptionJob(jobId: UUID): WhisperJobDetailResponse

    fun getSegmentsByResult(resultId: UUID): List<WhisperSegmentDto>
}

@Configuration
class WhisperClientConfig {

    @Bean("whisperRestClientBuilder")
    fun whisperRestClientBuilder(properties: WhisperProperties): RestClient.Builder {
        val factory = SimpleClientHttpRequestFactory().apply {
            setConnectTimeout(Duration.ofSeconds(15))
            setReadTimeout(Duration.ofSeconds(properties.timeoutSeconds.coerceAtLeast(10)))
        }
        return RestClient.builder().requestFactory(factory)
    }

    @Bean("transcriptionTaskExecutor")
    fun transcriptionTaskExecutor(): Executor = Executors.newFixedThreadPool(4)
}

@Component
class HttpWhisperStudioClient(
    private val properties: WhisperProperties,
    whisperRestClientBuilder: RestClient.Builder
) : WhisperStudioClient {

    private val restClient: RestClient = whisperRestClientBuilder
        .baseUrl(properties.baseUrl.trimEnd('/'))
        .build()

    private val authLock = ReentrantLock()
    @Volatile
    private var cachedBearerToken: String? = null
    @Volatile
    private var cachedTokenExpiresAt: Instant = Instant.EPOCH

    override fun uploadAudio(
        audioBytes: ByteArray,
        filename: String,
        contentType: String?,
        projectId: UUID?
    ): WhisperMediaUploadResponse {
        val safeFilename = filename.ifBlank { "audio.m4a" }
        val mediaType = runCatching {
            if (!contentType.isNullOrBlank()) MediaType.parseMediaType(contentType) else MediaType.APPLICATION_OCTET_STREAM
        }.getOrDefault(MediaType.APPLICATION_OCTET_STREAM)

        val fileResource = object : ByteArrayResource(audioBytes) {
            override fun getFilename(): String = safeFilename
        }
        val fileHeaders = HttpHeaders().apply {
            this.contentType = mediaType
        }
        val multipartBody = LinkedMultiValueMap<String, Any>().apply {
            add("file", HttpEntity(fileResource, fileHeaders))
            if (projectId != null) {
                add("project_id", projectId.toString())
            }
        }

        return executeWhisperCall("upload audio") { headers ->
            restClient.post()
                .uri("/files/upload")
                .headers { it.addAll(headers) }
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(multipartBody)
                .retrieve()
                .body(WhisperMediaUploadResponse::class.java)
                ?: throw WhisperIntegrationException("Whisper upload returned empty body")
        }
    }

    override fun createTranscriptionJob(
        mediaFileId: UUID,
        languageMode: String,
        idempotencyKey: String?
    ): WhisperJobResponse {
        val request = WhisperCreateJobRequest(
            mediaFileId = mediaFileId,
            modelId = properties.defaultModel.takeIf { it.isNotBlank() },
            languageMode = languageMode.ifBlank { "auto" },
            wordTimestampsEnabled = true,
            vadEnabled = true,
            conditionOnPreviousText = false
        )
        return executeWhisperCall("create transcription job") { headers ->
            restClient.post()
                .uri("/transcriptions")
                .headers { h ->
                    h.addAll(headers)
                    if (!idempotencyKey.isNullOrBlank()) {
                        h.set("Idempotency-Key", idempotencyKey)
                    }
                }
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(WhisperJobResponse::class.java)
                ?: throw WhisperIntegrationException("Whisper create transcription returned empty body")
        }
    }

    override fun getTranscriptionJob(jobId: UUID): WhisperJobDetailResponse =
        executeWhisperCall("fetch transcription job $jobId") { headers ->
            restClient.get()
                .uri("/transcriptions/{jobId}", jobId)
                .headers { it.addAll(headers) }
                .retrieve()
                .body(WhisperJobDetailResponse::class.java)
                ?: throw WhisperIntegrationException("Whisper job detail returned empty body")
        }

    override fun getSegmentsByResult(resultId: UUID): List<WhisperSegmentDto> {
        val allSegments = mutableListOf<WhisperSegmentDto>()
        var page = 1
        var totalPages = 1
        while (page <= totalPages) {
            val response = executeWhisperCall("fetch segments page $page for result $resultId") { headers ->
                restClient.get()
                    .uri { uriBuilder ->
                        uriBuilder.path("/segments/by-result/{resultId}")
                            .queryParam("page", page)
                            .queryParam("page_size", 500)
                            .build(resultId)
                    }
                    .headers { it.addAll(headers) }
                    .retrieve()
                    .body(WhisperPaginatedSegmentsResponse::class.java)
                    ?: throw WhisperIntegrationException("Whisper segments response was empty")
            }
            allSegments += response.items
            totalPages = response.pages.coerceAtLeast(1)
            if (response.items.isEmpty()) break
            page += 1
        }
        return allSegments.sortedBy { it.segmentIndex }
    }

    private fun <T> executeWhisperCall(operation: String, block: (HttpHeaders) -> T): T {
        val headers = resolveAuthHeaders()
        return try {
            block(headers)
        } catch (ex: WhisperIntegrationException) {
            throw ex
        } catch (ex: Exception) {
            throw WhisperIntegrationException("Whisper Studio failed to $operation: ${ex.message}", ex)
        }
    }

    private fun resolveAuthHeaders(): HttpHeaders {
        val headers = HttpHeaders()
        val apiKey = properties.apiKey.trim()
        if (apiKey.isNotEmpty()) {
            headers.set("X-API-Key", apiKey)
            return headers
        }

        val token = getOrLoginBearerToken()
        headers.setBearerAuth(token)
        return headers
    }

    private fun getOrLoginBearerToken(): String {
        val now = Instant.now()
        val existing = cachedBearerToken
        if (existing != null && now.isBefore(cachedTokenExpiresAt.minusSeconds(30))) {
            return existing
        }
        return authLock.withLock {
            val rechecked = cachedBearerToken
            if (rechecked != null && Instant.now().isBefore(cachedTokenExpiresAt.minusSeconds(30))) {
                return rechecked
            }
            val email = properties.serviceEmail.trim()
            val password = properties.servicePassword
            if (email.isEmpty() || password.isEmpty()) {
                throw WhisperIntegrationException(
                    "Whisper Studio credentials are not configured (set WHISPER_API_KEY or WHISPER_SERVICE_EMAIL/WHISPER_SERVICE_PASSWORD)"
                )
            }
            val tokenResponse = try {
                restClient.post()
                    .uri("/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(WhisperLoginRequest(usernameOrEmail = email, password = password))
                    .retrieve()
                    .body(WhisperTokenResponse::class.java)
            } catch (ex: Exception) {
                throw WhisperIntegrationException("Whisper Studio service login failed: ${ex.message}", ex)
            } ?: throw WhisperIntegrationException("Whisper Studio login returned empty response")

            cachedBearerToken = tokenResponse.accessToken
            cachedTokenExpiresAt = Instant.now().plusSeconds(tokenResponse.expiresInSec.coerceAtLeast(60))
            tokenResponse.accessToken
        }
    }
}
