package com.vakedit.core.database.repository

import com.vakedit.core.database.dao.SavedTextStyleDao
import com.vakedit.core.database.mapper.SavedTextStyleMapper
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.repository.TextStyleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock

class TextStyleRepositoryImpl(
    private val dao: SavedTextStyleDao,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : TextStyleRepository {

    override fun observeAllStyles(): Flow<List<SavedTextStyle>> =
        dao.observeActive().map { list -> list.map(SavedTextStyleMapper::toDomain) }

    override suspend fun getStyleById(id: String): SavedTextStyle? =
        dao.getById(id)?.let(SavedTextStyleMapper::toDomain)

    override suspend fun saveStyle(style: SavedTextStyle) {
        val stamp = if (style.updatedAtEpochMs > 0L) style.updatedAtEpochMs else nowEpochMs()
        dao.upsert(SavedTextStyleMapper.toEntity(style.copy(updatedAtEpochMs = stamp), isDeleted = false))
    }

    override suspend fun deleteStyle(id: String) {
        val existing = dao.getById(id) ?: return
        if (!existing.isSynced) {
            dao.hardDelete(id)
        } else {
            dao.softDelete(id, nowEpochMs())
        }
    }

    override suspend fun getPendingSyncStyles(): List<Pair<SavedTextStyle, Boolean>> =
        dao.getPendingSync().map { entity ->
            SavedTextStyleMapper.toDomain(entity) to entity.isDeleted
        }

    override suspend fun markStyleSynced(id: String) {
        dao.markSynced(id)
    }

    override suspend fun purgeDeletedStyle(id: String) {
        dao.hardDelete(id)
    }

    override suspend fun upsertFromRemote(styles: List<SavedTextStyle>) {
        if (styles.isEmpty()) return
        dao.upsertAll(styles.map { SavedTextStyleMapper.toEntity(it.copy(isSynced = true), isDeleted = false) })
    }
}
