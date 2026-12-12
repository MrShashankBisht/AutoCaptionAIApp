package com.weshot.core.database.repository

import com.weshot.core.database.dao.ProjectDao
import com.weshot.core.database.entity.ProjectEntity
import com.weshot.core.database.mapper.ProjectMapper
import com.weshot.core.database.seed.FirstLaunchSeeder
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
            rows.map { map -> map.values.sortedByDescending { it.updatedAtEpochMs } }

        override suspend fun getById(id: String): ProjectEntity? = rows.value[id]

        override suspend fun count(): Int = rows.value.size

        override suspend fun upsert(entity: ProjectEntity) {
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
}
