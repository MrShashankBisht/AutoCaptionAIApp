package com.vakedit.core.database.repository

import com.vakedit.core.database.seed.FirstLaunchSeeder
import com.vakedit.core.database.web.ProjectRecordStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WebProjectRepositoryTest {

    private class FakeRecordStore : ProjectRecordStore {
        private val entries = linkedMapOf<String, Pair<Double, String>>()

        override suspend fun getAllProjectJsons(): List<String> =
            entries.entries.sortedByDescending { it.value.first }.map { it.value.second }

        override suspend fun getProjectJson(id: String): String? = entries[id]?.second

        override suspend fun putProject(id: String, updatedAtEpochMs: Double, projectJson: String) {
            entries[id] = updatedAtEpochMs to projectJson
        }

        override suspend fun deleteProject(id: String) {
            entries.remove(id)
        }

        override suspend fun count(): Int = entries.size
    }

    @Test
    fun webProjectRepository_seedSaveDuplicateRenameDeleteAndImportExport() = runTest {
        var now = 10_000L
        var seq = 0
        val repo = WebProjectRepository(
            store = FakeRecordStore(),
            firstLaunchSeeder = FirstLaunchSeeder(nowEpochMs = { now }),
            nowEpochMs = { now },
            idGenerator = { "web_copy_${++seq}" }
        )

        repo.seedDemoProjectIfEmpty()
        repo.seedDemoProjectIfEmpty()
        val seeded = repo.observeAllProjects().first()
        assertEquals(1, seeded.size)
        assertEquals(FirstLaunchSeeder.DEMO_PROJECT_TITLE, seeded.first().title)

        now = 20_000L
        val dup = repo.duplicateProject(seeded.first().id)
        assertNotNull(dup)
        assertEquals("LIGHTHOUSE (Copy)", dup.title)

        now = 30_000L
        repo.renameProject(dup.id, "  Web Studio Cut ")
        assertEquals("Web Studio Cut", repo.getProjectById(dup.id)?.title)

        val engineJson = """{"captions":[{"id":"web_cap_1","text":"Offline Wasm","startMs":100,"endMs":1500}]}"""
        val imported = repo.importEngineTimelineJson(dup.id, engineJson).getOrThrow()
        assertTrue(imported.textLayers.any { it.text == "Offline Wasm" })
        assertTrue(repo.exportProjectTimelineJson(dup.id).getOrThrow().contains("Offline Wasm"))

        repo.deleteProject(seeded.first().id)
        assertNull(repo.getProjectById(seeded.first().id))
    }
}
