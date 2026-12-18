package com.vakedit.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "saved_text_styles")
data class SavedTextStyleEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val fontId: String,
    val fontSizeSp: Float,
    val letterSpacingEm: Float,
    val lineHeightMultiplier: Float,
    val alignment: String,
    val textColorArgb: Long,
    val borderColorArgb: Long?,
    val hasShadow: Boolean,
    val opacity: Float,
    val scale: Float,
    val defaultTrackLane: Int,
    val animationPreset: String?,
    val updatedAtEpochMs: Long,
    @ColumnInfo(defaultValue = "0")
    val isSynced: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val isDeleted: Boolean = false
)
