package com.weshot.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room KMP entity storing indexed project metadata alongside the full serialized [VideoProject] snapshot.
 */
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val durationMs: Long,
    val coverUri: String?,
    val projectJson: String
)
