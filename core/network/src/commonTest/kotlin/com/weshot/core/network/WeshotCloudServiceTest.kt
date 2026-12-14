package com.weshot.core.network

import com.weshot.core.domain.engine.ApplyEngineTimelineUseCase
import com.weshot.core.domain.engine.EngineApplyMode
import com.weshot.core.domain.model.AppEnvironmentConfig
import com.weshot.core.domain.model.CloudCaptionMode
import com.weshot.core.domain.model.OAuthProvider
import com.weshot.core.domain.model.ProjectSyncMetadata
import com.weshot.core.domain.model.SavedTextStyle
import com.weshot.core.domain.model.TextAlignment
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.repository.TextStyleRepository
import com.weshot.core.network.auth.InMemoryTokenStorage
import com.weshot.core.network.auth.SessionTokenStore
import com.weshot.core.network.client.WeshotApiClient
import com.weshot.core.network.client.createWeshotHttpClient
import com.weshot.core.network.service.WeshotCloudService
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WeshotCloudServiceTest {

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
                        content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@weshot.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
                        status = HttpStatusCode.OK,
                        headers = jsonHeaders
                    )
                }
                path.endsWith("/api/v1/auth/oauth/google") -> {
                    respond(
                        content = """{"accessToken":"acc-1","refreshToken":"ref-1","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@weshot.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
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
                            content = """{"id":"u1","email":"u@weshot.app","displayName":"Refreshed Editor","linkedProviders":["GOOGLE"]}""",
                            status = HttpStatusCode.OK,
                            headers = jsonHeaders
                        )
                    }
                }
                path.endsWith("/api/v1/auth/refresh") -> {
                    respond(
                        content = """{"accessToken":"acc-2","refreshToken":"ref-2","tokenType":"Bearer","expiresInSeconds":3600,"user":{"id":"u1","email":"u@weshot.app","displayName":"Editor","linkedProviders":["GOOGLE"]}}""",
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
        val apiClient = WeshotApiClient(
            httpClient = createWeshotHttpClient(mockEngine),
            environmentConfig = AppEnvironmentConfig("https://www.shashankbisht.com/weshot-dev", "development"),
            tokenStore = tokenStore
        )
        val cloudService = WeshotCloudService(
            apiClient = apiClient,
            tokenStore = tokenStore,
            projectRepository = projectRepo,
            textStyleRepository = styleRepo,
            pollIntervalMs = 1L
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
}
