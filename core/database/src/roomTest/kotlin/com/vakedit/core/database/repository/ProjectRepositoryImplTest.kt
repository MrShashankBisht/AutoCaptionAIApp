package com.vakedit.core.database.repository

import com.vakedit.core.database.dao.ProjectDao
import com.vakedit.core.database.dao.ProjectFolderDao
import com.vakedit.core.database.dao.SavedTextStyleDao
import com.vakedit.core.database.entity.ProjectEntity
import com.vakedit.core.database.entity.ProjectFolderEntity
import com.vakedit.core.database.entity.SavedTextStyleEntity
import com.vakedit.core.database.mapper.ProjectMapper
import com.vakedit.core.database.preferences.AppPreferencesRepository
import com.vakedit.core.database.preferences.InMemoryPreferenceKeyValueStorage
import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.domain.model.AspectRatio
import com.vakedit.core.domain.model.ProjectFolder
import com.vakedit.core.domain.model.SavedTextStyle
import com.vakedit.core.domain.model.TextAlignment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProjectRepositoryImplTest {

    private class FakeProjectDao : ProjectDao {
        private val rows = MutableStateFlow<Map<String, ProjectEntity>>(emptyMap())

        override fun observeAll(): Flow<List<ProjectEntity>> =
            rows.map { map ->
                map.values.filter { it.deletedAtEpochMs == null }.sortedByDescending { it.updatedAtEpochMs }
            }

        override fun observeTrashed(): Flow<List<ProjectEntity>> =
            rows.map { map ->
                map.values.filter { it.deletedAtEpochMs != null }.sortedByDescending { it.deletedAtEpochMs }
            }

        override suspend fun getAll(): List<ProjectEntity> =
            rows.value.values.filter { it.deletedAtEpochMs == null }.sortedByDescending { it.updatedAtEpochMs }

        override suspend fun getByFolderId(folderId: String): List<ProjectEntity> =
            rows.value.values.filter { it.folderId == folderId }

        override suspend fun getDirty(): List<ProjectEntity> =
            rows.value.values.filter { it.isDirty && it.deletedAtEpochMs == null }.sortedBy { it.updatedAtEpochMs }

        override suspend fun getById(id: String): ProjectEntity? = rows.value[id]

        override suspend fun count(): Int = rows.value.size

        override suspend fun upsert(entity: ProjectEntity) {
            rows.value = rows.value + (entity.id to entity)
        }

        override suspend fun deleteById(id: String) {
            rows.value = rows.value - id
        }

        override suspend fun deleteAllTrashed() {
            rows.value = rows.value.filterValues { it.deletedAtEpochMs == null }
        }
    }

    private class FakeProjectFolderDao : ProjectFolderDao {
        private val rows = MutableStateFlow<Map<String, ProjectFolderEntity>>(emptyMap())

        override fun observeAll(): Flow<List<ProjectFolderEntity>> =
            rows.map { map ->
                map.values.sortedWith(compareByDescending<ProjectFolderEntity> { it.isSystem }.thenBy { it.createdAtEpochMs })
            }

        override suspend fun getAll(): List<ProjectFolderEntity> =
            rows.value.values.sortedWith(compareByDescending<ProjectFolderEntity> { it.isSystem }.thenBy { it.createdAtEpochMs })

        override suspend fun getById(id: String): ProjectFolderEntity? = rows.value[id]

        override suspend fun count(): Int = rows.value.size

        override suspend fun upsert(entity: ProjectFolderEntity) {
            rows.value = rows.value + (entity.id to entity)
        }

        override suspend fun deleteById(id: String) {
            rows.value = rows.value - id
        }
    }

    @Test
    fun `seedDemoProjectIfEmpty inserts LIGHTHOUSE once and is idempotent`() = runTest {
        val dao = FakeProjectDao()
        var time = 1_000L
        var seq = 0
        val repo = ProjectRepositoryImpl(
            projectDao = dao,
            mapper = ProjectMapper(),
            firstLaunchSeeder = FirstLaunchSeeder(nowEpochMs = { time }),
            nowEpochMs = { time },
            idGenerator = { "copy_${++seq}" }
        )

        repo.seedDemoProjectIfEmpty()
        repo.seedDemoProjectIfEmpty()

        val all = repo.observeAllProjects().first()
        assertEquals(1, all.size)
        val demo = all.first()
        assertEquals(FirstLaunchSeeder.DEMO_PROJECT_ID, demo.id)
        assertEquals(FirstLaunchSeeder.DEMO_PROJECT_TITLE, demo.title)
        assertEquals(1, demo.clips.size)
        assertEquals(1, demo.textLayers.size)
        assertEquals(1, demo.audioClips.size)
    }

    @Test
    fun `save duplicate rename and delete roundtrip preserves full snapshot`() = runTest {
        val dao = FakeProjectDao()
        var time = 2_000L
        var seq = 0
        val seeder = FirstLaunchSeeder(nowEpochMs = { time })
        val repo = ProjectRepositoryImpl(
            projectDao = dao,
            mapper = ProjectMapper(),
            firstLaunchSeeder = seeder,
            nowEpochMs = { time },
            idGenerator = { "copy_${++seq}" }
        )

        val original = seeder.createDemoProject()
        repo.saveProject(original)

        time = 3_000L
        val duplicated = repo.duplicateProject(original.id)
        assertNotNull(duplicated)
        assertEquals("LIGHTHOUSE (Copy)", duplicated.title)
        assertEquals(original.clips, duplicated.clips)
        assertEquals(original.textLayers, duplicated.textLayers)
        assertEquals(original.audioClips, duplicated.audioClips)

        time = 4_000L
        repo.renameProject(duplicated.id, "  Sunset Coast  ")
        val renamed = repo.getProjectById(duplicated.id)
        assertNotNull(renamed)
        assertEquals("Sunset Coast", renamed.title)
        assertEquals(4_000L, renamed.updatedAtEpochMs)

        val ordered = repo.observeAllProjects().first()
        assertEquals(listOf(duplicated.id, original.id), ordered.map { it.id })

        repo.deleteProject(original.id)
        assertNull(repo.getProjectById(original.id))
        assertTrue(repo.observeAllProjects().first().size == 1)
    }

    @Test
    fun `importEngineTimelineJson saves captions directly to database and exports json`() = runTest {
        val dao = FakeProjectDao()
        var time = 5_000L
        val seeder = FirstLaunchSeeder(nowEpochMs = { time })
        val repo = ProjectRepositoryImpl(
            projectDao = dao,
            mapper = ProjectMapper(),
            firstLaunchSeeder = seeder,
            nowEpochMs = { time }
        )

        val original = seeder.createDemoProject()
        repo.saveProject(original)

        val engineJson = """
            {
              "captions": [
                {
                  "id": "srv_cap_1",
                  "text": "Auto Caption Line",
                  "startMs": 200,
                  "endMs": 2400,
                  "style": {
                    "fontId": "oswald",
                    "textColorHex": "#FFFFFF"
                  }
                }
              ]
            }
        """.trimIndent()

        time = 6_000L
        val updated = repo.importEngineTimelineJson(original.id, engineJson).getOrThrow()
        assertTrue(updated.textLayers.any { it.id == "srv_cap_1" && it.text == "Auto Caption Line" })

        val persisted = repo.getProjectById(original.id)
        assertNotNull(persisted)
        assertTrue(persisted.textLayers.any { it.id == "srv_cap_1" })

        val exportedJson = repo.exportProjectTimelineJson(original.id).getOrThrow()
        assertTrue(exportedJson.contains("Auto Caption Line"))
    }

    private class FakeSavedTextStyleDao : SavedTextStyleDao {
        private val rows = MutableStateFlow<Map<String, SavedTextStyleEntity>>(emptyMap())

        override fun observeActive(): Flow<List<SavedTextStyleEntity>> =
            rows.map { m -> m.values.filter { !it.isDeleted }.sortedByDescending { it.updatedAtEpochMs } }

        override suspend fun getById(id: String): SavedTextStyleEntity? =
            rows.value[id]?.takeIf { !it.isDeleted }

        override suspend fun getPendingSync(): List<SavedTextStyleEntity> =
            rows.value.values.filter { !it.isSynced || it.isDeleted }

        override suspend fun upsert(entity: SavedTextStyleEntity) {
            rows.value = rows.value + (entity.id to entity)
        }

        override suspend fun upsertAll(entities: List<SavedTextStyleEntity>) {
            rows.value = rows.value + entities.associateBy { it.id }
        }

        override suspend fun markSynced(id: String) {
            rows.value[id]?.let { rows.value = rows.value + (id to it.copy(isSynced = true)) }
        }

        override suspend fun softDelete(id: String, updatedAtEpochMs: Long) {
            rows.value[id]?.let {
                rows.value = rows.value + (id to it.copy(isDeleted = true, isSynced = false, updatedAtEpochMs = updatedAtEpochMs))
            }
        }

        override suspend fun hardDelete(id: String) {
            rows.value = rows.value - id
        }
    }

    @Test
    fun `text style repository persists, soft deletes synced styles, and tracks project sync metadata`() = runTest {
        val projectDao = FakeProjectDao()
        val styleDao = FakeSavedTextStyleDao()
        var now = 10_000L
        val seeder = FirstLaunchSeeder(nowEpochMs = { now })
        val projectRepo = ProjectRepositoryImpl(
            projectDao = projectDao,
            firstLaunchSeeder = seeder,
            nowEpochMs = { now }
        )
        val styleRepo = TextStyleRepositoryImpl(dao = styleDao, nowEpochMs = { now })

        val proj = seeder.createDemoProject()
        projectRepo.saveProject(proj)
        assertEquals(1, projectRepo.getDirtyProjectsWithMetadata().size)

        projectRepo.markProjectSynced(proj.id, remoteId = "srv-uuid-1", remoteVersion = 0L, syncedAtEpochMs = 10_500L)
        assertEquals(0, projectRepo.getDirtyProjectsWithMetadata().size)
        val meta = projectRepo.getSyncMetadata(proj.id)
        assertEquals("srv-uuid-1", meta?.remoteId)
        assertEquals(0L, meta?.remoteVersion)

        // Saving local edit marks dirty while preserving remoteId/remoteVersion
        projectRepo.saveProject(proj.copy(title = "Edited", updatedAtEpochMs = 11_000L))
        val dirty = projectRepo.getDirtyProjectsWithMetadata()
        assertEquals(1, dirty.size)
        assertEquals("srv-uuid-1", dirty[0].second.remoteId)
        assertEquals(0L, dirty[0].second.remoteVersion)

        val style = SavedTextStyle(
            id = "st-1",
            name = "My Neon",
            fontId = "oswald",
            fontSizeSp = 30f,
            alignment = TextAlignment.CENTER,
            textColorArgb = 0xFF7A78FFL,
            updatedAtEpochMs = 10_000L,
            isSynced = false
        )
        styleRepo.saveStyle(style)
        assertEquals(1, styleRepo.observeAllStyles().first().size)
        styleRepo.markStyleSynced("st-1")
        assertTrue(styleRepo.getPendingSyncStyles().isEmpty())

        styleRepo.deleteStyle("st-1")
        assertTrue(styleRepo.observeAllStyles().first().isEmpty())
        val pending = styleRepo.getPendingSyncStyles()
        assertEquals(1, pending.size)
        assertTrue(pending[0].second)
    }

    @Test
    fun `folder management, trash recovery, and app preferences persist properly`() = runTest {
        val projectDao = FakeProjectDao()
        val folderDao = FakeProjectFolderDao()
        var now = 20_000L
        val seeder = FirstLaunchSeeder(nowEpochMs = { now })
        val projectRepo = ProjectRepositoryImpl(
            projectDao = projectDao,
            firstLaunchSeeder = seeder,
            nowEpochMs = { now }
        )
        val folderRepo = ProjectFolderRepositoryImpl(
            folderDao = folderDao,
            projectDao = projectDao,
            nowEpochMs = { now }
        )

        folderRepo.ensureSystemFolders()
        val createdFolder = folderRepo.createFolder("Reels").getOrThrow()
        assertEquals(3, folderRepo.observeFolders().first().size)

        val proj = seeder.createDemoProject()
        projectRepo.saveProject(proj)
        projectRepo.moveProjectToFolder(proj.id, createdFolder.id)
        assertEquals(createdFolder.id, projectRepo.getProjectById(proj.id)?.folderId)

        // Move to trash & restore
        projectRepo.moveToTrash(proj.id)
        assertTrue(projectRepo.observeAllProjects().first().isEmpty())
        assertEquals(1, projectRepo.observeTrashedProjects().first().size)

        projectRepo.restoreFromTrash(proj.id)
        assertEquals(1, projectRepo.observeAllProjects().first().size)
        assertTrue(projectRepo.observeTrashedProjects().first().isEmpty())

        // Deleting custom folder moves project back to Default
        folderRepo.deleteFolder(createdFolder.id).getOrThrow()
        assertEquals(ProjectFolder.DEFAULT_ID, projectRepo.getProjectById(proj.id)?.folderId)

        // Preferences
        val prefs = AppPreferencesRepository(InMemoryPreferenceKeyValueStorage())
        assertTrue(!prefs.preferences.value.hasSeenOnboarding)
        prefs.markOnboardingSeen()
        prefs.setDefaultAspectRatio(AspectRatio.RATIO_16_9)
        assertTrue(prefs.preferences.value.hasSeenOnboarding)
        assertEquals(AspectRatio.RATIO_16_9, prefs.preferences.value.defaultAspectRatio)
    }
}
