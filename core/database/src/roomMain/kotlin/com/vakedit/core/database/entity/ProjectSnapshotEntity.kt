package com.vakedit.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "project_snapshots")
data class ProjectSnapshotEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val label: String,
    val createdAtEpochMs: Long,
    val isAutoSave: Boolean,
    val projectJson: String
)

@Entity(tableName = "project_templates")
data class ProjectTemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val createdAtEpochMs: Long,
    val aspectRatioName: String,
    val clipSlots: Int,
    val serializedProjectJson: String
)
