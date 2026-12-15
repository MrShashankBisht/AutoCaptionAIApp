package com.vakedit.core.domain.repository

import com.vakedit.core.domain.model.SavedTextStyle
import kotlinx.coroutines.flow.Flow

interface TextStyleRepository {
    fun observeAllStyles(): Flow<List<SavedTextStyle>>
    suspend fun getStyleById(id: String): SavedTextStyle?
    suspend fun saveStyle(style: SavedTextStyle)
    suspend fun deleteStyle(id: String)
    suspend fun getPendingSyncStyles(): List<Pair<SavedTextStyle, Boolean>>
    suspend fun markStyleSynced(id: String)
    suspend fun purgeDeletedStyle(id: String)
    suspend fun upsertFromRemote(styles: List<SavedTextStyle>)
}
