package com.vakedit.core.network

import com.vakedit.core.domain.engine.ApplyEngineTimelineUseCase
import com.vakedit.core.domain.engine.EngineApplyMode
import com.vakedit.core.domain.model.AppEnvironmentConfig
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.ProjectSyncMetadata
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AutoSyncStatus
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import com.vakedit.core.network.auth.GoogleOAuthCallbackBus
import com.vakedit.core.network.auth.InMemoryTokenStorage
import com.vakedit.core.network.auth.SessionTokenStore
import com.vakedit.core.network.client.VakEditApiClient
import com.vakedit.core.network.client.createVakEditHttpClient
import com.vakedit.core.network.service.VakEditCloudService
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VakEditCloudServiceTest {

    private class FakeProjectRepo : ProjectRepository {
        val projects = MutableStateFlow<Map<String, VideoProject>>(emptyMap())
        val metas = mutableMapOf<String, ProjectSyncMetadata>()

        override fun observeAllProjects(): Flow<List<VideoProject>> =
            projects.map { it.values.toList() }

        override suspend fun getProjectById(id: String): VideoProject? = projects.value[id]

        override suspend fun saveProject(project: VideoProject) {
            projects.value = projects.value + (project.id to project)
            val prev = metas[project.id]
            metas[project.id] = ProjectSyncMetadata(
                projectId = project.id,
                remoteId = prev?.remoteId,
                remoteVersion = prev?.remoteVersion,
                isDirty = true,
                lastSyncedAtEpochMs = prev?.lastSyncedAtEpochMs
            )
        }

        override suspend fun duplicateProject(id: String): VideoProject? = null
        override suspend fun renameProject(id: String, newTitle: String) = Unit
        override suspend fun deleteProject(id: String) = Unit
        override suspend fun seedDemoProjectIfEmpty() = Unit

        override suspend fun getSyncMetadata(projectId: String): ProjectSyncMetadata? = metas[projectId]

        override suspend fun getDirtyProjectsWithMetadata(): List<Pair<VideoProject, ProjectSyncMetadata>> =
            metas.values.filter { it.isDirty }.mapNotNull { m ->
                val p = projects.value[m.projectId] ?: return@mapNotNull null
                p to m
            }

        override suspend fun getAllSyncMetadata(): List<ProjectSyncMetadata> = metas.values.toList()

        override suspend fun markProjectSynced(projectId: String, remoteId: String, remoteVersion: Long, syncedAtEpochMs: Long) {
            metas[projectId] = ProjectSyncMetadata(projectId, remoteId, remoteVersion, isDirty = false, lastSyncedAtEpochMs = syncedAtEpochMs)
        }

        override suspend fun upsertSyncedFromRemote(project: VideoProject, remoteId: String, remoteVersion: Long, syncedAtEpochMs: Long) {
            projects.value = projects.value + (project.id to project)
            metas[project.id] = ProjectSyncMetadata(project.id, remoteId, remoteVersion, isDirty = false, lastSyncedAtEpochMs = syncedAtEpochMs)
        }
    }

    private class FakeTextStyleRepo : TextStyleRepository {
        private val rows = MutableStateFlow<Map<String, Pair<SavedTextStyle, Boolean>>>(emptyMap())

        override fun observeAllStyles(): Flow<List<SavedTextStyle>> =
            rows.map { m -> m.values.filter { !it.second }.map { it.first } }

        override suspend fun getStyleById(id: String): SavedTextStyle? = rows.value[id]?.first

        override suspend fun saveStyle(style: SavedTextStyle) {
            rows.value = rows.value + (style.id to (style to false))
        }

        override suspend fun deleteStyle(id: String) {
            rows.value[id]?.let { rows.value = rows.value + (id to (it.first.copy(isSynced = false) to true)) }
        }

        override suspend fun getPendingSyncStyles(): List<Pair<SavedTextStyle, Boolean>> =
            rows.value.values.filter { !it.first.isSynced || it.second }

        override suspend fun markStyleSynced(id: String) {
            rows.value[id]?.let { rows.value = rows.value + (id to (it.first.copy(isSynced = true) to it.second)) }
        }

        override suspend fun purgeDeletedStyle(id: String) {
            rows.value = rows.value - id
        }

        override suspend fun upsertFromRemote(styles: List<SavedTextStyle>) {
            val next = rows.value.toMutableMap()
            styles.forEach { s -> next[s.id] = s.copy(isSynced = true) to false }
            rows.value = next
        }
    }

    @Test
    fun `login, 401 refresh rotation, syncAll, and audio caption polling work end to end`() = runTest {
        var meAttempts = 0
        var pollCount = 0
        val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/api/v1/auth/google/status") -> {
                    respond(
                        content = """{"enabled":true,"message":"Google Sign-In is ready"}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/auth/google/complete") -> {
                    respond(
                        content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/auth/oauth/google") -> {
                    respond(
                        content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/users/me") && request.method == HttpMethod.Get -> {
                    meAttempts++
                    if (meAttempts == 1) {
                        respond(
                            content = """{"title":"Unauthorized","status":401,"detail":"Expired"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = jsonHeaders
                        )
                    } else {
                        assertEquals("Bearer acc-2", request.headers[HttpHeaders.Authorization])
                        respond(
                            content = """{"id":"u1","email":"u@vakedit.app","displayName":"Refreshed Editor","linkedProviders":["GOOGLE"]}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders
                        )
                    }
                }
                path.endsWith("/api/v1/auth/refresh") -> {
                    respond(
                        content = """{"accessToken":"acc-2","refreshToken":"ref-2","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/text-styles") && request.method == HttpMethod.Post -> {
                    respond(
                        content = """{"id":"11111111-1111-4111-8111-111111111111","userId":"u1","name":"Custom Pop","fontId":"oswald","fontSizeSp":30.0,"textColorArgb":4294967295,"createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}""",
                        status = HttpStatusCode.Created,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/text-styles") && request.method == HttpMethod.Get -> {
                    respond(
                        content = """[{"id":"11111111-1111-4111-8111-111111111111","userId":"u1","name":"Custom Pop","fontId":"oswald","fontSizeSp":30.0,"textColorArgb":4294967295,"createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}]""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/projects") && request.method == HttpMethod.Post -> {
                    respond(
                        content = """{"id":"srv-p1","userId":"u1","title":"Local Edit","projectJson":"{}","version":0,"createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}""",
                        status = HttpStatusCode.Created,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/projects") && request.method == HttpMethod.Get -> {
                    respond(
                        content = """{"items":[],"page":0,"size":50,"totalElements":0,"totalPages":0}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/transcriptions/audio") -> {
                    respond(
                        content = """{"id":"job-1","userId":"u1","status":"PENDING","languageMode":"auto","captionMode":"MULTI_LAYER","createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}""",
                        status = HttpStatusCode.Accepted,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/transcriptions/job-1") -> {
                    pollCount++
                    if (pollCount == 1) {
                        respond(
                            content = """{"id":"job-1","userId":"u1","status":"PROCESSING","languageMode":"auto","captionMode":"MULTI_LAYER","createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:01Z"}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders
                        )
                    } else {
                        val timelineJson = """{"schemaVersion":1,"textLayers":[{"id":"l0","text":"Hello","startMs":0,"endMs":1200,"fontId":"oswald","fontSizeSp":28.0,"trackLane":0,"offsetYNorm":0.8},{"id":"l1","text":"Hello","startMs":0,"endMs":600,"fontId":"oswald","fontSizeSp":31.0,"trackLane":1,"offsetYNorm":0.68},{"id":"l2","text":"CAPTIONS • EN","startMs":0,"endMs":2000,"fontId":"bebas_neue","fontSizeSp":22.0,"trackLane":2,"offsetYNorm":0.18}]}"""
                        val escaped = timelineJson.replace("\"", "\\\"")
                        respond(
                            content = """{"id":"job-1","userId":"u1","status":"COMPLETED","languageMode":"auto","detectedLanguage":"en","captionMode":"MULTI_LAYER","engineTimelineJson":"$escaped","createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:02Z"}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders
                        )
                    }
                }
                else -> error("Unexpected request: ${request.method} $path")
            }
        }

        val tokenStore = SessionTokenStore(InMemoryTokenStorage())
        val projectRepo = FakeProjectRepo()
        val styleRepo = FakeTextStyleRepo()
        val apiClient = VakEditApiClient(
            httpClient = createVakEditHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig("https://dev.vakedit.com", "development"),
            tokenStore = tokenStore
        )
        val cloudService = VakEditCloudService(
            apiClient = apiClient,
            tokenStore = tokenStore,
            projectRepository = projectRepo,
            textStyleRepository = styleRepo,
            syncScope = backgroundScope,
            pollIntervalMs = 1L,
            autoSyncDebounceMs = 0L
        )

        // 1. One-click Google status + ticket exchange
        val status = cloudService.checkGoogleOAuthStatus().getOrThrow()
        assertTrue(status.enabled)
        val session = cloudService.completeGoogleTicket("ticket-123").getOrThrow()
        assertEquals("acc-1", session.accessToken)

        // 2. Refresh on 401
        val refreshedProfile = cloudService.refreshProfile().getOrThrow()
        assertEquals("Refreshed Editor", refreshedProfile.displayName)
        assertEquals("acc-2", cloudService.sessionState.value?.accessToken)

        // 3. Seed local dirty project and unsynced text style, then syncAll()
        val localProj = VideoProject(
            id = "local-p1",
            title = "Local Edit",
            createdAtEpochMs = 1000L,
            updatedAtEpochMs = 2000L
        )
        projectRepo.saveProject(localProj)
        styleRepo.saveStyle(
            SavedTextStyle(
                id = "11111111-1111-4111-8111-111111111111",
                name = "Custom Pop",
                fontId = "oswald",
                alignment = TextAlignment.CENTER,
                updatedAtEpochMs = 1500L,
                isSynced = false
            )
        )

        val summary = cloudService.syncAll().getOrThrow()
        assertEquals(1, summary.pushedCount)
        assertTrue(summary.stylesSyncedCount >= 1)
        assertEquals("srv-p1", projectRepo.getSyncMetadata("local-p1")?.remoteId)
        assertTrue(styleRepo.observeAllStyles().first().first().isSynced)

        // 4. Audio transcription polling + EngineTimelineResponse apply
        val job = cloudService.generateCaptionsFromAudio(
            audioBytes = byteArrayOf(1, 2, 3, 4),
            fileName = "speech.m4a",
            contentType = "audio/mp4",
            projectId = "local-p1",
            captionMode = CloudCaptionMode.MULTI_LAYER
        ).getOrThrow()
        assertEquals("COMPLETED", job.status)
        assertEquals("en", job.detectedLanguage)
        assertNotNull(job.engineTimelineJson)

        val applied = ApplyEngineTimelineUseCase().applyJsonToProject(
            project = localProj,
            rawJson = job.engineTimelineJson!!,
            mode = EngineApplyMode.MERGE
        ).getOrThrow()
        assertEquals(setOf(0, 1, 2), applied.textLayers.map { it.trackLane }.toSet())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `offline saves queue locally and automatically sync when internet reconnects`() = runTest {
        var projectCreateCalls = 0
        var styleCreateCalls = 0
        val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val mockEngine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = testDispatcher
                addHandler { request ->
                    val path = request.url.encodedPath
                    when {
                        path.endsWith("/api/v1/auth/google/complete") -> {
                            respond(
                                content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                                status = HttpStatusCode.OK,
                                headers = jsonHeaders
                            )
                        }
                        path.endsWith("/api/v1/text-styles") && request.method == HttpMethod.Post -> {
                            styleCreateCalls++
                            respond(
                                content = """{"id":"22222222-2222-4222-8222-222222222222","userId":"u1","name":"Offline Style","fontId":"oswald","fontSizeSp":30.0,"textColorArgb":4294967295,"createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}""",
                                status = HttpStatusCode.Created,
                                headers = jsonHeaders
                            )
                        }
                        path.endsWith("/api/v1/text-styles") && request.method == HttpMethod.Get -> {
                            respond(content = "[]", status = HttpStatusCode.OK, headers = jsonHeaders)
                        }
                        path.endsWith("/api/v1/projects") && request.method == HttpMethod.Post -> {
                            projectCreateCalls++
                            respond(
                                content = """{"id":"srv-offline-1","userId":"u1","title":"Offline Draft","projectJson":"{}","version":0,"createdAt":"2026-12-13T10:00:00Z","updatedAt":"2026-12-13T10:00:00Z"}""",
                                status = HttpStatusCode.Created,
                                headers = jsonHeaders
                            )
                        }
                        path.endsWith("/api/v1/projects") && request.method == HttpMethod.Get -> {
                            respond(
                                content = """{"items":[],"page":0,"size":50,"totalElements":0,"totalPages":0}""",
                                status = HttpStatusCode.OK,
                                headers = jsonHeaders
                            )
                        }
                        else -> error("Unexpected request: ${request.method} $path")
                    }
                }
            }
        )

        val connectivityFlow = MutableStateFlow(false)
        val connectivity = object : NetworkConnectivityPort {
            override val isOnline: StateFlow<Boolean> = connectivityFlow.asStateFlow()
        }
        val tokenStore = SessionTokenStore(InMemoryTokenStorage())
        val projectRepo = FakeProjectRepo()
        val styleRepo = FakeTextStyleRepo()
        val apiClient = VakEditApiClient(
            httpClient = createVakEditHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig("https://dev.vakedit.com", "development"),
            tokenStore = tokenStore
        )
        val testSyncScope = CoroutineScope(SupervisorJob() + testDispatcher)
        try {
            val cloudService = VakEditCloudService(
                apiClient = apiClient,
                tokenStore = tokenStore,
                projectRepository = projectRepo,
                textStyleRepository = styleRepo,
                connectivity = connectivity,
                syncScope = testSyncScope,
                pollIntervalMs = 1L,
                autoSyncDebounceMs = 0L
            )

            cloudService.completeGoogleTicket("ticket-1").getOrThrow()

            // 1. Offline save queues locally without hitting server
            projectRepo.saveProject(
                VideoProject(
                    id = "offline-p1",
                    title = "Offline Draft",
                    createdAtEpochMs = 1000L,
                    updatedAtEpochMs = 2000L
                )
            )
            styleRepo.saveStyle(
                SavedTextStyle(
                    id = "22222222-2222-4222-8222-222222222222",
                    name = "Offline Style",
                    fontId = "oswald",
                    alignment = TextAlignment.CENTER,
                    updatedAtEpochMs = 1500L,
                    isSynced = false
                )
            )
            cloudService.requestAutoSync()
            advanceUntilIdle()

            assertEquals(0, projectCreateCalls)
            assertEquals(0, styleCreateCalls)
            assertEquals(
                AutoSyncStatus.OFFLINE_QUEUED,
                cloudService.syncState.value.status,
                "syncState was ${cloudService.syncState.value}"
            )
            assertEquals(2, cloudService.syncState.value.pendingChangesCount)
            assertTrue(projectRepo.getSyncMetadata("offline-p1")?.isDirty == true)

            // 2. Internet comes back -> automatically syncs queued changes to server
            connectivityFlow.value = true
            advanceUntilIdle()

            assertEquals(1, projectCreateCalls)
            assertEquals(1, styleCreateCalls)
            assertEquals(AutoSyncStatus.SYNCED, cloudService.syncState.value.status)
            assertEquals(0, cloudService.syncState.value.pendingChangesCount)
            assertEquals("srv-offline-1", projectRepo.getSyncMetadata("offline-p1")?.remoteId)
            assertTrue(projectRepo.getSyncMetadata("offline-p1")?.isDirty == false)
        } finally {
            testSyncScope.cancel()
        }
    }

    @Test
    fun `concurrent 401 refresh rotates once and revoked refresh clears expired session`() = runTest {
        var refreshCalls = 0
        var shouldFailRefresh = false
        val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/api/v1/auth/google/complete") -> {
                    respond(
                        content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/auth/refresh") -> {
                    refreshCalls++
                    if (shouldFailRefresh) {
                        respond(
                            content = """{"title":"Unauthorized","status":401,"detail":"Refresh token has expired or been revoked"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = jsonHeaders
                        )
                    } else {
                        respond(
                            content = """{"accessToken":"acc-2","refreshToken":"ref-2","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders
                        )
                    }
                }
                path.endsWith("/api/v1/users/me") -> {
                    val authHeader = request.headers[HttpHeaders.Authorization]
                    if (authHeader == "Bearer acc-2" && !shouldFailRefresh) {
                        respond(
                            content = """{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders
                        )
                    } else {
                        respond(
                            content = """{"title":"Unauthorized","status":401,"detail":"Expired"}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = jsonHeaders
                        )
                    }
                }
                else -> error("Unexpected request: ${request.method} $path")
            }
        }

        val tokenStore = SessionTokenStore(InMemoryTokenStorage())
        val apiClient = VakEditApiClient(
            httpClient = createVakEditHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig("https://dev.vakedit.com", "development"),
            tokenStore = tokenStore
        )
        val cloudService = VakEditCloudService(
            apiClient = apiClient,
            tokenStore = tokenStore,
            projectRepository = FakeProjectRepo(),
            textStyleRepository = FakeTextStyleRepo(),
            syncScope = backgroundScope,
            autoSyncDebounceMs = 0L
        )

        cloudService.completeGoogleTicket("ticket-1").getOrThrow()

        // Concurrent 401s must only trigger one refresh rotation
        val results = listOf(
            async { cloudService.refreshProfile() },
            async { cloudService.refreshProfile() }
        ).awaitAll()
        assertTrue(results.all { it.isSuccess })
        assertEquals(1, refreshCalls)
        assertEquals("acc-2", cloudService.sessionState.value?.accessToken)

        // When refresh fails with 401, session is cleared instead of staying stuck signed-in
        shouldFailRefresh = true
        val expiredResult = runCatching { apiClient.getMyProfile() }
        assertTrue(expiredResult.isFailure)
        assertNull(cloudService.sessionState.value)

        // GoogleOAuthCallbackBus buffers cold-start emissions before subscription
        val bus = GoogleOAuthCallbackBus()
        bus.emitTicket("pre-sub-ticket")
        val firstEvent = bus.tickets.first()
        assertEquals("pre-sub-ticket", firstEvent.getOrNull())
    }

    @Test
    fun `deleteAccount calls DELETE users me and clears session while preserving local drafts`() = runTest {
        var deleteAccountCalls = 0
        val jsonHeaders = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

        val mockEngine = MockEngine { request ->
            val path = request.url.encodedPath
            when {
                path.endsWith("/api/v1/auth/google/complete") -> {
                    respond(
                        content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@vakedit.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/users/me") && request.method == HttpMethod.Delete -> {
                    assertEquals("Bearer acc-1", request.headers[HttpHeaders.Authorization])
                    deleteAccountCalls++
                    respond(content = "", status = HttpStatusCode.NoContent)
                }
                else -> error("Unexpected request: ${request.method} $path")
            }
        }

        val tokenStore = SessionTokenStore(InMemoryTokenStorage())
        val projectRepo = FakeProjectRepo()
        projectRepo.saveProject(
            VideoProject(
                id = "local-keep-1",
                title = "Local Keep",
                createdAtEpochMs = 1000L,
                updatedAtEpochMs = 1000L
            )
        )
        val apiClient = VakEditApiClient(
            httpClient = createVakEditHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig("https://vakedit.com", "production"),
            tokenStore = tokenStore
        )
        val cloudService = VakEditCloudService(
            apiClient = apiClient,
            tokenStore = tokenStore,
            projectRepository = projectRepo,
            textStyleRepository = FakeTextStyleRepo(),
            syncScope = backgroundScope,
            autoSyncDebounceMs = 0L
        )

        cloudService.completeGoogleTicket("ticket-del").getOrThrow()
        assertNotNull(cloudService.sessionState.value)

        cloudService.deleteAccount().getOrThrow()

        assertEquals(1, deleteAccountCalls)
        assertNull(cloudService.sessionState.value)
        assertNotNull(projectRepo.getProjectById("local-keep-1"))
    }
}
