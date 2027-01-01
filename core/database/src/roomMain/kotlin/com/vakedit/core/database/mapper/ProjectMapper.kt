package com.vakedit.core.database.mapper

import com.vakedit.core.database.entity.ProjectEntity
import com.vakedit.core.database.entity.SavedTextStyleEntity
import com.vakedit.core.domain.model.ProjectSyncMetadata
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.TextAlignment
import com.vakedit.core.domain.model.VideoProject
import com.vakedit.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Serializes and deserializes [VideoProject] snapshots into [ProjectEntity] rows.
 */
class ProjectMapper(
    private val json: Json = defaultJson,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) {
    fun toEntity(
        project: VideoProject,
        existing: ProjectEntity? = null,
        isDirty: Boolean = true
    ): ProjectEntity = ProjectEntity(
        id = project.id,
        title = project.title,
        createdAtEpochMs = project.createdAtEpochMs,
        updatedAtEpochMs = project.updatedAtEpochMs,
        durationMs = evaluateSpeedCurve.totalProjectDurationMs(project),
        coverUri = project.clips.firstOrNull()?.sourceUri,
        projectJson = json.encodeToString(project),
        remoteId = existing?.remoteId,
        remoteVersion = existing?.remoteVersion,
        isDirty = isDirty,
        lastSyncedAtEpochMs = existing?.lastSyncedAtEpochMs,
        folderId = project.folderId.ifBlank { VideoProject.DEFAULT_FOLDER_ID },
        deletedAtEpochMs = project.deletedAtEpochMs
    )

    fun toDomain(entity: ProjectEntity): VideoProject? =
        runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }
            .getOrNull()
            ?.copy(
                folderId = entity.folderId.ifBlank { VideoProject.DEFAULT_FOLDER_ID },
                deletedAtEpochMs = entity.deletedAtEpochMs
            )

    fun toSyncMetadata(entity: ProjectEntity): ProjectSyncMetadata = ProjectSyncMetadata(
        projectId = entity.id,
        remoteId = entity.remoteId,
        remoteVersion = entity.remoteVersion,
        isDirty = entity.isDirty,
        lastSyncedAtEpochMs = entity.lastSyncedAtEpochMs
    )

    companion object {
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}

object SavedTextStyleMapper {
    fun toEntity(
        style: SavedTextStyle,
        isDeleted: Boolean = false
    ): SavedTextStyleEntity = SavedTextStyleEntity(
        id = style.id,
        name = style.name,
        fontId = style.fontId,
        fontSizeSp = style.fontSizeSp,
        letterSpacingEm = style.letterSpacingEm,
        lineHeightMultiplier = style.lineHeightMultiplier,
        alignment = style.alignment.name,
        textColorArgb = style.textColorArgb,
        borderColorArgb = style.borderColorArgb,
        hasShadow = style.hasShadow,
        opacity = style.opacity,
        scale = style.scale,
        defaultTrackLane = style.defaultTrackLane,
        animationPreset = style.animationPreset,
        updatedAtEpochMs = style.updatedAtEpochMs,
        isSynced = style.isSynced,
        isDeleted = isDeleted
    )

    fun toDomain(entity: SavedTextStyleEntity): SavedTextStyle = SavedTextStyle(
        id = entity.id,
        name = entity.name,
        fontId = entity.fontId,
        fontSizeSp = entity.fontSizeSp,
        letterSpacingEm = entity.letterSpacingEm,
        lineHeightMultiplier = entity.lineHeightMultiplier,
        alignment = runCatching { TextAlignment.valueOf(entity.alignment) }.getOrDefault(TextAlignment.CENTER),
        textColorArgb = entity.textColorArgb,
        borderColorArgb = entity.borderColorArgb,
        hasShadow = entity.hasShadow,
        opacity = entity.opacity,
        scale = entity.scale,
        defaultTrackLane = entity.defaultTrackLane,
        animationPreset = entity.animationPreset,
        updatedAtEpochMs = entity.updatedAtEpochMs,
        isSynced = entity.isSynced
    )
}
