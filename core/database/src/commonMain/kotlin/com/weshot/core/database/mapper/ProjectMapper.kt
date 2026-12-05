package com.weshot.core.database.mapper

import com.weshot.core.database.entity.ProjectEntity
import com.weshot.core.domain.model.VideoProject
import com.weshot.core.domain.usecase.EvaluateSpeedCurveUseCase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Serializes and deserializes [VideoProject] snapshots into [ProjectEntity] rows.
 */
class ProjectMapper(
    private val json: Json = defaultJson,
    private val evaluateSpeedCurve: EvaluateSpeedCurveUseCase = EvaluateSpeedCurveUseCase()
) {
    fun toEntity(project: VideoProject): ProjectEntity = ProjectEntity(
        id = project.id,
        title = project.title,
        createdAtEpochMs = project.createdAtEpochMs,
        updatedAtEpochMs = project.updatedAtEpochMs,
        durationMs = evaluateSpeedCurve.totalProjectDurationMs(project),
        coverUri = project.clips.firstOrNull()?.sourceUri,
        projectJson = json.encodeToString(project)
    )

    fun toDomain(entity: ProjectEntity): VideoProject? =
        runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }.getOrNull()

    companion object {
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
