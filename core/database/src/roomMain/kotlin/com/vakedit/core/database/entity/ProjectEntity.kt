package com.vakedit.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room KMP entity storing indexed project metadata alongside the full serialized [VideoProject] snapshot
 * and optional cloud-sync metadata (`remoteId`, `remoteVersion`, `isDirty`, `lastSyncedAtEpochMs`).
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
    val projectJson: String,
    val remoteId: String? = null,
    val remoteVersion: Long? = null,
    @ColumnInfo(defaultValue = "1")
    val isDirty: Boolean = true,
    val lastSyncedAtEpochMs: Long? = null,
    @ColumnInfo(defaultValue = "'default'")
    val folderId: String = "default",
    val deletedAtEpochMs: Long? = null
)
