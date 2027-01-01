package com.vakedit.core.domain.model

import kotlinx.serialization.Serializable

/**
 * Folder container for organizing [VideoProject] items on the Home Dashboard.
 */
@Serializable
data class ProjectFolder(
    val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    val isSystem: Boolean = false,
    val colorHex: Long = 0xFF7A78FFL
) {
    init {
        require(id.isNotBlank()) { "ProjectFolder id must not be blank" }
        require(name.isNotBlank()) { "ProjectFolder name must not be blank" }
    }

    companion object {
        const val DEFAULT_ID = VideoProject.DEFAULT_FOLDER_ID
        const val IMPORTED_ID = VideoProject.IMPORTED_FOLDER_ID
    }
}
