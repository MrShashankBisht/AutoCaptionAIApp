package com.vakedit.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "project_folders")
data class ProjectFolderEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    @ColumnInfo(defaultValue = "0")
    val isSystem: Boolean = false,
    @ColumnInfo(defaultValue = "4286216447")
    val colorHex: Long = 0xFF7A78FFL
)
