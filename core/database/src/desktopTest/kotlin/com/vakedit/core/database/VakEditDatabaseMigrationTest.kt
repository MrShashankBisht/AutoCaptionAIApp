package com.vakedit.core.database

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.vakedit.core.database.entity.SavedTextStyleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class VakEditDatabaseMigrationTest {

    @Test
    fun `migration 1 to 2 preserves existing projects and creates saved_text_styles`() = runTest {
        val tempFile = Files.createTempFile("vakedit_mig_", ".db").toFile()
        tempFile.deleteOnExit()

        // Seed v1 schema matching 1.json
        val driver = BundledSQLiteDriver()
        val conn = driver.open(tempFile.absolutePath)
        try {
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `projects` (
                    `id` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `createdAtEpochMs` INTEGER NOT NULL,
                    `updatedAtEpochMs` INTEGER NOT NULL,
                    `durationMs` INTEGER NOT NULL,
                    `coverUri` TEXT,
                    `projectJson` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)
                """.trimIndent()
            )
            conn.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, '21f794cb3fdc43ae447c570ea1ea7bd6')"
            )
            conn.execSQL(
                """
                INSERT INTO projects (id, title, createdAtEpochMs, updatedAtEpochMs, durationMs, coverUri, projectJson)
                VALUES ('p1', 'Legacy Project', 1000, 2000, 5000, NULL, '{"id":"p1","title":"Legacy Project","createdAtEpochMs":1000,"updatedAtEpochMs":2000}')
                """.trimIndent()
            )
            conn.execSQL("PRAGMA user_version = 1")
        } finally {
            conn.close()
        }

        val db = Room.databaseBuilder<VakEditDatabase>(name = tempFile.absolutePath)
            .addMigrations(
                VakEditDatabase.MIGRATION_1_2,
                VakEditDatabase.MIGRATION_2_3,
                VakEditDatabase.MIGRATION_3_4
            )
            .setDriver(BundledSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

        try {
            val migrated = db.projectDao().getById("p1")
            assertNotNull(migrated)
            assertEquals("Legacy Project", migrated.title)
            assertEquals("default", migrated.folderId)
            assertTrue(migrated.deletedAtEpochMs == null)
            assertTrue(migrated.isDirty)

            db.projectFolderDao().upsert(
                com.vakedit.core.database.entity.ProjectFolderEntity(
                    id = "reels",
                    name = "Reels",
                    createdAtEpochMs = 4000L,
                    isSystem = false
                )
            )
            assertNotNull(db.projectFolderDao().getById("reels"))

            db.savedTextStyleDao().upsert(
                SavedTextStyleEntity(
                    id = "style-1",
                    name = "Studio Bold",
                    fontId = "oswald",
                    fontSizeSp = 28f,
                    letterSpacingEm = 0f,
                    lineHeightMultiplier = 1.2f,
                    alignment = "CENTER",
                    textColorArgb = 0xFFFFFFFFL,
                    borderColorArgb = 0xFF000000L,
                    hasShadow = true,
                    opacity = 1.0f,
                    scale = 1.0f,
                    defaultTrackLane = 0,
                    animationPreset = null,
                    updatedAtEpochMs = 3000L
                )
            )
            val loadedStyle = db.savedTextStyleDao().getById("style-1")
            assertNotNull(loadedStyle)
            assertEquals("Studio Bold", loadedStyle.name)
        } finally {
            db.close()
        }
    }
}
