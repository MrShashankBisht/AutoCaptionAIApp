package com.weshot.core.network.service

import com.weshot.core.domain.model.AuthSession
import com.weshot.core.domain.model.CloudCaptionMode
import com.weshot.core.domain.model.CloudSyncSummary
import com.weshot.core.domain.model.CloudTranscriptionJob
import com.weshot.core.domain.model.CloudUserProfile
import com.weshot.core.domain.model.OAuthProvider
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.port.AutoCaptionPort
import com.weshot.core.domain.port.CloudAuthPort
import com.weshot.core.domain.port.CloudSyncPort
import com.weshot.core.domain.port.GoogleOAuthStatus
import com.weshot.core.domain.repository.ProjectRepository
import com.weshot.core.domain.repository.TextStyleRepository
import com.weshot.core.network.auth.SessionTokenStore
import com.weshot.core.network.client.WeshotApiClient
import com.weshot.core.network.client.WeshotApiException
import com.weshot.core.network.client.weshotNetworkJson
import com.weshot.core.network.dto.CreateProjectRequestDto
import com.weshot.core.network.dto.ProjectAssetDto
import com.weshot.core.network.dto.ProjectResponseDto
import com.weshot.core.network.dto.UpdateProjectRequestDto
import com.weshot.core.network.dto.UpdateUserProfileRequestDto
import com.weshot.core.network.dto.UpsertTextStyleRequestDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.encodeToString

class WeshotCloudService(
    private val apiClient: WeshotApiClient,
    private val tokenStore: SessionTokenStore,
    private val projectRepository: ProjectRepository,
    private val textStyleRepository: TextStyleRepository,
    private val pollIntervalMs: Long = 1_200L,
    private val maxPollAttempts: Int = 120,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : CloudAuthPort, CloudSyncPort, AutoCaptionPort {

    override val sessionState: StateFlow<AuthSession?> = tokenStore.sessionState

    override suspend fun restoreSession(): AuthSession? = tokenStore.currentSession()

    override suspend fun checkGoogleOAuthStatus(): Result<GoogleOAuthStatus> = runCatching {
        val dto = apiClient.getGoogleOAuthStatus()
        GoogleOAuthStatus(enabled = dto.enabled, message = dto.message)
    }

    override suspend fun completeGoogleTicket(ticket: String): Result<AuthSession> = runCatching {
        val dto = apiClient.completeGoogleTicket(ticket.trim())
        val session = dto.toDomain()
        tokenStore.saveSession(session)
        session
    }

    override suspend fun loginWithOAuth(
        provider: OAuthProvider,
        token: String,
        isAuthorizationCode: Boolean,
        redirectUri: String?
    ): Result<AuthSession> = runCatching {
        val dto = apiClient.loginWithOAuth(
            provider = provider,
            token = token.trim(),
            isAuthorizationCode = isAuthorizationCode,
            redirectUri = redirectUri
        )
        val session = dto.toDomain()
        tokenStore.saveSession(session)
        session
    }

    override suspend fun refreshProfile(): Result<CloudUserProfile> = runCatching {
        val profile = apiClient.getMyProfile().toDomain()
        tokenStore.updateUserProfile(profile)
        profile
    }

    override suspend fun updateProfile(
        displayName: String?,
        avatarUrl: String?,
        bio: String?
    ): Result<CloudUserProfile> = runCatching {
        val profile = apiClient.updateMyProfile(
            UpdateUserProfileRequestDto(
                displayName = displayName,
                avatarUrl = avatarUrl,
                bio = bio
            )
        ).toDomain()
        tokenStore.updateUserProfile(profile)
        profile
    }

    override suspend fun logout(): Result<Unit> = runCatching {
        val refreshToken = tokenStore.currentSession()?.refreshToken
        if (!refreshToken.isNullOrBlank()) {
            runCatching { apiClient.logout(refreshToken) }
        }
        tokenStore.clearAll()
    }

    override suspend fun syncAll(): Result<CloudSyncSummary> = runCatching {
        if (tokenStore.currentSession() == null) {
            error("Sign in to sync projects and styles")
        }

        val stylesSynced = syncTextStyles().getOrThrow()

        var pushed = 0
        var pulled = 0
        var conflicts = 0
        val nowMs = nowEpochMs()
        val clientIso = Instant.fromEpochMilliseconds(nowMs).toString()

        // 1. Push dirty local projects
        val dirtyProjects = projectRepository.getDirtyProjectsWithMetadata()
        for ((project, meta) in dirtyProjects) {
            val projectJson = weshotNetworkJson.encodeToString(project)
            val assets = extractLocalAssets(project)
            val projectUpdatedIso = Instant.fromEpochMilliseconds(project.updatedAtEpochMs).toString()

            if (meta.remoteId == null) {
                val created = apiClient.createProject(
                    CreateProjectRequestDto(
                        title = project.title,
                        projectJson = projectJson,
                        clientUpdatedAt = projectUpdatedIso,
                        assets = assets
                    )
                )
                projectRepository.markProjectSynced(
                    projectId = project.id,
                    remoteId = created.id,
                    remoteVersion = created.version,
                    syncedAtEpochMs = nowMs
                )
                pushed++
            } else {
                try {
                    val updated = apiClient.updateProject(
                        projectId = meta.remoteId!!,
                        request = UpdateProjectRequestDto(
                            title = project.title,
                            projectJson = projectJson,
                            expectedVersion = meta.remoteVersion ?: 0L,
                            clientUpdatedAt = projectUpdatedIso,
                            assets = assets
                        )
                    )
                    projectRepository.markProjectSynced(
                        projectId = project.id,
                        remoteId = updated.id,
                        remoteVersion = updated.version,
                        syncedAtEpochMs = nowMs
                    )
                    pushed++
                } catch (ex: WeshotApiException) {
                    if (ex.statusCode == 409) {
                        conflicts++
                        val remoteLatest = apiClient.getProject(meta.remoteId!!)
                        val remoteTs = parseRemoteTimestampMs(remoteLatest)
                        if (project.updatedAtEpochMs >= remoteTs) {
                            val forced = apiClient.updateProject(
                                projectId = remoteLatest.id,
                                request = UpdateProjectRequestDto(
                                    title = project.title,
                                    projectJson = projectJson,
                                    expectedVersion = remoteLatest.version,
                                    clientUpdatedAt = projectUpdatedIso,
                                    assets = assets
                                )
                            )
                            projectRepository.markProjectSynced(
                                projectId = project.id,
                                remoteId = forced.id,
                                remoteVersion = forced.version,
                                syncedAtEpochMs = nowMs
                            )
                            pushed++
                        } else {
                            val remoteDomain = runCatching {
                                weshotNetworkJson.decodeFromString<VideoProject>(remoteLatest.projectJson)
                            }.getOrNull()
                            if (remoteDomain != null) {
                                projectRepository.upsertSyncedFromRemote(
                                    project = remoteDomain.copy(id = project.id),
                                    remoteId = remoteLatest.id,
                                    remoteVersion = remoteLatest.version,
                                    syncedAtEpochMs = nowMs
                                )
                                pulled++
                            }
                        }
                    } else {
                        throw ex
                    }
                }
            }
        }

        // 2. Pull delta updates from remote
        val updatedAfter = tokenStore.getLastProjectSyncIso()
        val remotePage = apiClient.listProjects(page = 0, size = 50, updatedAfter = updatedAfter)
        val allMetadataByRemoteId = projectRepository.getAllSyncMetadata()
            .filter { it.remoteId != null }
            .associateBy { it.remoteId!! }

        for (remote in remotePage.items) {
            val localMeta = allMetadataByRemoteId[remote.id]
            if (localMeta != null && localMeta.isDirty) {
                continue
            }
            val parsed = runCatching {
                weshotNetworkJson.decodeFromString<VideoProject>(remote.projectJson)
            }.getOrNull() ?: continue
            val localId = localMeta?.projectId ?: parsed.id.ifBlank { remote.id }
            val existingLocal = projectRepository.getProjectById(localId)
            val resolvedId = if (existingLocal != null && localMeta == null && existingLocal.id != remote.id) {
                remote.id
            } else {
                localId
            }
            projectRepository.upsertSyncedFromRemote(
                project = parsed.copy(id = resolvedId),
                remoteId = remote.id,
                remoteVersion = remote.version,
                syncedAtEpochMs = nowMs
            )
            pulled++
        }

        tokenStore.setLastProjectSyncIso(clientIso)
        CloudSyncSummary(
            pushedCount = pushed,
            pulledCount = pulled,
            conflictsResolved = conflicts,
            stylesSyncedCount = stylesSynced
        )
    }

    override suspend fun syncTextStyles(): Result<Int> = runCatching {
        if (tokenStore.currentSession() == null) {
            error("Sign in to sync text styles")
        }
        var syncedCount = 0
        val pending = textStyleRepository.getPendingSyncStyles()
        for ((style, isDeleted) in pending) {
            if (isDeleted) {
                apiClient.deleteTextStyle(style.id)
                textStyleRepository.purgeDeletedStyle(style.id)
                syncedCount++
            } else {
                val dto = UpsertTextStyleRequestDto.from(style)
                apiClient.createTextStyle(dto)
                textStyleRepository.markStyleSynced(style.id)
                syncedCount++
            }
        }

        val remoteStyles = apiClient.listTextStyles()
        textStyleRepository.upsertFromRemote(remoteStyles.map { it.toDomain() })
        syncedCount + remoteStyles.size
    }

    override suspend fun generateCaptionsFromAudio(
        audioBytes: ByteArray,
        fileName: String,
        contentType: String,
        projectId: String?,
        languageMode: String,
        captionMode: CloudCaptionMode,
        stylePreset: String?,
        textStyleId: String?,
        onStatusUpdate: (String) -> Unit
    ): Result<CloudTranscriptionJob> = runCatching {
        if (tokenStore.currentSession() == null) {
            error("Sign in on Dashboard to use AI Auto Captions")
        }
        onStatusUpdate("Uploading audio to WESHOT Cloud...")
        val remoteProjectId = projectId?.let { projectRepository.getSyncMetadata(it)?.remoteId }
        val initial = apiClient.uploadAudioForTranscription(
            audioBytes = audioBytes,
            fileName = fileName,
            contentType = contentType,
            projectId = remoteProjectId,
            languageMode = languageMode,
            captionMode = captionMode,
            stylePreset = stylePreset,
            textStyleId = textStyleId
        )

        var current = initial
        var attempt = 0
        while (current.status !in setOf("COMPLETED", "FAILED")) {
            if (attempt >= maxPollAttempts) {
                error("Transcription timed out waiting for Whisper Studio")
            }
            onStatusUpdate("Transcribing (${current.status.lowercase()})...")
            delay(pollIntervalMs)
            current = apiClient.getTranscriptionJob(current.id)
            attempt++
        }

        if (current.status == "FAILED") {
            error(current.errorMessage ?: "Transcription job failed on server")
        }
        current.toDomain()
    }

    private fun extractLocalAssets(project: VideoProject): List<ProjectAssetDto> {
        val assets = mutableListOf<ProjectAssetDto>()
        project.clips.forEach { clip ->
            assets += ProjectAssetDto(assetType = "VIDEO", localStoragePath = clip.sourceUri)
        }
        project.videoOverlays.forEach { ov ->
            assets += ProjectAssetDto(assetType = "VIDEO", localStoragePath = ov.sourceUri)
        }
        project.audioClips.forEach { audio ->
            assets += ProjectAssetDto(assetType = "AUDIO", localStoragePath = audio.assetPath)
        }
        return assets.distinctBy { it.assetType to it.localStoragePath }
    }

    private fun parseRemoteTimestampMs(remote: ProjectResponseDto): Long {
        val candidate = remote.clientUpdatedAt ?: remote.updatedAt
        return runCatching { Instant.parse(candidate).toEpochMilliseconds() }.getOrDefault(0L)
    }
}
