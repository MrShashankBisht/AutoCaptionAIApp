package com.vakedit.core.database.repository

import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.repository.TextStyleRepository
import kotlinx.browser.window
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Clock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
private data class WebTextStyleRecord(
    val style: SavedTextStyle,
    val isDeleted: Boolean = false
)

class WebTextStyleRepository(
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) : TextStyleRepository {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val records = MutableStateFlow<Map<String, WebTextStyleRecord>>(loadInitial())

    override fun observeAllStyles(): Flow<List<SavedTextStyle>> =
        records.map { map ->
            map.values
                .filter { !it.isDeleted }
                .map { it.style }
                .sortedByDescending { it.updatedAtEpochMs }
        }

    override suspend fun getStyleById(id: String): SavedTextStyle? =
        records.value[id]?.takeIf { !it.isDeleted }?.style

    override suspend fun saveStyle(style: SavedTextStyle) {
        val stamp = if (style.updatedAtEpochMs > 0L) style.updatedAtEpochMs else nowEpochMs()
        val next = records.value + (style.id to WebTextStyleRecord(style.copy(updatedAtEpochMs = stamp), false))
        persist(next)
    }

    override suspend fun deleteStyle(id: String) {
        val existing = records.value[id] ?: return
        val next = if (!existing.style.isSynced) {
            records.value - id
        } else {
            records.value + (id to existing.copy(
                style = existing.style.copy(isSynced = false, updatedAtEpochMs = nowEpochMs()),
                isDeleted = true
            ))
        }
        persist(next)
    }

    override suspend fun getPendingSyncStyles(): List<Pair<SavedTextStyle, Boolean>> =
        records.value.values
            .filter { !it.style.isSynced || it.isDeleted }
            .map { it.style to it.isDeleted }

    override suspend fun markStyleSynced(id: String) {
        val existing = records.value[id] ?: return
        persist(records.value + (id to existing.copy(style = existing.style.copy(isSynced = true))))
    }

    override suspend fun purgeDeletedStyle(id: String) {
        persist(records.value - id)
    }

    override suspend fun upsertFromRemote(styles: List<SavedTextStyle>) {
        if (styles.isEmpty()) return
        val updated = records.value.toMutableMap()
        styles.forEach { s ->
            updated[s.id] = WebTextStyleRecord(s.copy(isSynced = true), false)
        }
        persist(updated)
    }

    private fun loadInitial(): Map<String, WebTextStyleRecord> {
        val raw = runCatching { window.localStorage.getItem(STORAGE_KEY) }.getOrNull() ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, WebTextStyleRecord>>(raw) }.getOrDefault(emptyMap())
    }

    private fun persist(map: Map<String, WebTextStyleRecord>) {
        records.value = map
        runCatching { window.localStorage.setItem(STORAGE_KEY, json.encodeToString(map)) }
    }

    private companion object {
        const val STORAGE_KEY = "vakedit_saved_text_styles_v1"
    }
}
