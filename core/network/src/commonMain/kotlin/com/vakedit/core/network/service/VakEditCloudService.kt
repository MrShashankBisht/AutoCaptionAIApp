package com.vakedit.core.network.service

import com.vakedit.core.domain.model.AuthSession
import com.vakedit.core.domain.model.CloudCaptionMode
import com.vakedit.core.domain.model.CloudSyncSummary
import com.vakedit.core.domain.model.CloudTranscriptionJob
import com.vakedit.core.domain.model.CloudUserProfile
import com.vakedit.core.domain.model.OAuthProvider
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.port.AutoCaptionPort
import com.vakedit.core.domain.port.AutoSyncStatus
import com.vakedit.core.domain.port.CloudAuthPort
import com.vakedit.core.domain.port.CloudSyncPort
import com.vakedit.core.domain.port.CloudSyncState
import com.vakedit.core.domain.port.GoogleOAuthStatus
import com.vakedit.core.domain.port.NetworkConnectivityPort
import com.vakedit.core.domain.repository.ProjectRepository
import com.vakedit.core.domain.repository.TextStyleRepository
import com.vakedit.core.network.auth.SessionTokenStore
import com.vakedit.core.network.client.VakEditApiClient
import com.vakedit.core.network.client.VakEditApiException
import com.vakedit.core.network.client.vakeditNetworkJson
import com.vakedit.core.network.dto.CreateProjectRequestDto
import com.vakedit.core.network.dto.ProjectAssetDto
import com.vakedit.core.network.dto.ProjectResponseDto
import com.vakedit.core.network.dto.UpdateProjectRequestDto
import com.vakedit.core.network.dto.UpdateUserProfileRequestDto
import com.vakedit.core.network.dto.UpsertTextStyleRequestDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.encodeToString

private object AlwaysOnlineConnectivity : NetworkConnectivityPort {
    override val isOnline: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
}

class VakEditCloudService(
    private val apiClient: VakEditApiClient,
    private val tokenStore: SessionTokenStore,
    private val projectRepository: ProjectRepository,
    private val textStyleRepository: TextStyleRepository,
    private val connectivity: NetworkConnectivityPort = AlwaysOnlineConnectivity,
    private val syncScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val pollIntervalMs: Long = 1_200L,
    private val maxPollAttempts: Int = 120,
    private val autoSyncDebounceMs: Long = 600L,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : CloudAuthPort, CloudSyncPort, AutoCaptionPort {

    override val sessionState: StateFlow<AuthSession?> = tokenStore.sessionState

    private val syncMutex = Mutex()
    private var autoSyncJob: Job? = null

    private val _syncState = MutableStateFlow(
        CloudSyncState(
            isOnline = connectivity.isOnline.value,
            status = if (connectivity.isOnline.value) AutoSyncStatus.IDLE else AutoSyncStatus.OFFLINE_QUEUED
        )
    )
    override val syncState: StateFlow<CloudSyncState> = _syncState.asStateFlow()

    init {
        observeConnectivityAndAutoSync()
    }

    private fun observeConnectivityAndAutoSync() {
        syncScope.launch {
            var wasOnline = connectivity.isOnline.value
            combine(connectivity.isOnline, tokenStore.sessionState) { online, session ->
                online to (session != null)
            }
                .distinctUntilChanged()
                .collect { (online, signedIn) ->
                    val pending = countPendingLocalChanges()
                    if (!online) {
                        _syncState.update {
                            it.copy(
                                isOnline = false,
                                pendingChangesCount = pending,
                                status = if (pending > 0) AutoSyncStatus.OFFLINE_QUEUED else AutoSyncStatus.IDLE,
                                lastMessage = if (pending > 0) {
                                    "Offline — $pending local change(s) queued for sync"
                                } else {
                                    "Offline — editing locally"
                                }
                            )
                        }
                    } else {
                        val reconnected = !wasOnline
                        _syncState.update {
                            it.copy(
                                isOnline = true,
                                pendingChangesCount = pending,
                                status = if (pending > 0 && !signedIn) AutoSyncStatus.IDLE else it.status
                            )
                        }
                        if (signedIn && (reconnected || pending > 0)) {
                            syncAll()
                        }
                    }
                    wasOnline = online
                }
        }
    }

    override fun requestAutoSync() {
        autoSyncJob?.cancel()
        autoSyncJob = syncScope.launch {
            val pending = countPendingLocalChanges()
            val online = connectivity.isOnline.value
            val signedIn = tokenStore.currentSession() != null
            if (!online) {
                _syncState.update {
                    it.copy(
                        isOnline = false,
                        pendingChangesCount = pending,
                        status = if (pending > 0) AutoSyncStatus.OFFLINE_QUEUED else AutoSyncStatus.IDLE,
                        lastMessage = if (pending > 0) {
                            "Offline — $pending change(s) saved locally, will sync when online"
                        } else {
                            "Offline — saved locally"
                        }
                    )
                }
                return@launch
            }
            if (!signedIn) {
                _syncState.update {
                    it.copy(
                        isOnline = true,
                        pendingChangesCount = pending,
                        status = AutoSyncStatus.IDLE,
                        lastMessage = null
                    )
                }
                return@launch
            }
            if (autoSyncDebounceMs > 0L) {
                delay(autoSyncDebounceMs)
            }
            if (connectivity.isOnline.value && tokenStore.currentSession() != null) {
                syncAll()
            }
        }
    }

    private suspend fun countPendingLocalChanges(): Int = runCatching {
        projectRepository.getDirtyProjectsWithMetadata().size +
            textStyleRepository.getPendingSyncStyles().size
    }.getOrDefault(0)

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
        autoSyncJob?.cancel()
        val refreshToken = tokenStore.currentSession()?.refreshToken
        if (!refreshToken.isNullOrBlank()) {
            runCatching { apiClient.logout(refreshToken) }
        }
        clearLocalSessionState()
    }

    override suspend fun deleteAccount(): Result<Unit> = runCatching {
        if (tokenStore.currentSession() == null) {
            error("Sign in to delete your VakEdit Cloud account")
        }
        autoSyncJob?.cancel()
        apiClient.deleteMyAccount()
        clearLocalSessionState()
    }

    private suspend fun clearLocalSessionState() {
        tokenStore.clearAll()
        val pending = countPendingLocalChanges()
        _syncState.update {
            it.copy(
                pendingChangesCount = pending,
                status = if (it.isOnline) AutoSyncStatus.IDLE else AutoSyncStatus.OFFLINE_QUEUED,
                lastMessage = null
            )
        }
    }

    override suspend fun syncAll(): Result<CloudSyncSummary> = syncMutex.withLock {
        val pending = countPendingLocalChanges()
        if (!connectivity.isOnline.value) {
            _syncState.update {
                it.copy(
                    isOnline = false,
                    pendingChangesCount = pending,
                    status = if (pending > 0) AutoSyncStatus.OFFLINE_QUEUED else AutoSyncStatus.IDLE,
                    lastMessage = "Offline — $pending local change(s) queued until internet returns"
                )
            }
            return@withLock Result.failure(
                IllegalStateException("Offline — saved locally. Changes will sync automatically when internet returns.")
            )
        }
        if (tokenStore.currentSession() == null) {
            return@withLock Result.failure(IllegalStateException("Sign in to sync projects and styles"))
        }

        _syncState.update {
            it.copy(
                isOnline = true,
                pendingChangesCount = pending,
                status = AutoSyncStatus.SYNCING,
                lastMessage = "Syncing with VakEdit Cloud..."
            )
        }

        val result = runCatching {
            val stylesSynced = syncTextStylesInternal()

            var pushed = 0
            var pulled = 0
            var conflicts = 0
            val nowMs = nowEpochMs()
            val clientIso = Instant.fromEpochMilliseconds(nowMs).toString()

        // 1. Push dirty local projects
        val dirtyProjects = projectRepository.getDirtyProjectsWithMetadata()
        for ((project, meta) in dirtyProjects) {
            val projectJson = vakeditNetworkJson.encodeToString(project)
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
                } catch (ex: VakEditApiException) {
                    when (ex.statusCode) {
                        409 -> {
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
                                    vakeditNetworkJson.decodeFromString<VideoProject>(remoteLatest.projectJson)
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
                        }
                        403, 404 -> {
                            // Remote project was deleted or belongs to a previous signed-in account; recreate for active user.
                            val recreated = apiClient.createProject(
                                CreateProjectRequestDto(
                                    title = project.title,
                                    projectJson = projectJson,
                                    clientUpdatedAt = projectUpdatedIso,
                                    assets = assets
                                )
                            )
                            projectRepository.markProjectSynced(
                                projectId = project.id,
                                remoteId = recreated.id,
                                remoteVersion = recreated.version,
                                syncedAtEpochMs = nowMs
                            )
                            pushed++
                        }
                        else -> throw ex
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
                vakeditNetworkJson.decodeFromString<VideoProject>(remote.projectJson)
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
        result.onSuccess { summary ->
            val remaining = countPendingLocalChanges()
            _syncState.update {
                it.copy(
                    isOnline = connectivity.isOnline.value,
                    pendingChangesCount = remaining,
                    status = AutoSyncStatus.SYNCED,
                    lastSyncedAtEpochMs = nowEpochMs(),
                    lastMessage = "Synced ${summary.pushedCount} pushed, ${summary.pulledCount} pulled, ${summary.stylesSyncedCount} styles"
                )
            }
        }.onFailure { err ->
            val remaining = countPendingLocalChanges()
            val onlineNow = connectivity.isOnline.value
            _syncState.update {
                it.copy(
                    isOnline = onlineNow,
                    pendingChangesCount = remaining,
                    status = if (!onlineNow) AutoSyncStatus.OFFLINE_QUEUED else AutoSyncStatus.ERROR,
                    lastMessage = if (!onlineNow) {
                        "Offline — $remaining change(s) saved locally, will sync when online"
                    } else {
                        err.message ?: "Sync failed — local changes preserved"
                    }
                )
            }
        }
        result
    }

    override suspend fun syncTextStyles(): Result<Int> = runCatching {
        if (!connectivity.isOnline.value) {
            error("Offline — text styles saved locally")
        }
        if (tokenStore.currentSession() == null) {
            error("Sign in to sync text styles")
        }
        syncTextStylesInternal()
    }

    private suspend fun syncTextStylesInternal(): Int {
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
        return syncedCount + remoteStyles.size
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
        onStatusUpdate("Uploading audio to VakEdit Cloud...")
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
