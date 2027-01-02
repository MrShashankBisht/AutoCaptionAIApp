package com.vakedit.core.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.vakedit.core.database.dao.ProjectDao
import com.vakedit.core.database.dao.ProjectFolderDao
import com.vakedit.core.database.dao.ProjectSnapshotDao
import com.vakedit.core.database.dao.SavedTextStyleDao
import com.vakedit.core.database.entity.ProjectEntity
import com.vakedit.core.database.entity.ProjectFolderEntity
import com.vakedit.core.database.entity.ProjectSnapshotEntity
import com.vakedit.core.database.entity.ProjectTemplateEntity
import com.vakedit.core.database.entity.SavedTextStyleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

@Database(
    entities = [
        ProjectEntity::class,
        SavedTextStyleEntity::class,
        ProjectSnapshotEntity::class,
        ProjectTemplateEntity::class,
        ProjectFolderEntity::class
    ],
    version = 4,
    exportSchema = true
)
@ConstructedBy(VakEditDatabaseConstructor::class)
abstract class VakEditDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun savedTextStyleDao(): SavedTextStyleDao
    abstract fun projectSnapshotDao(): ProjectSnapshotDao
    abstract fun projectFolderDao(): ProjectFolderDao

    companion object {
        const val DATABASE_NAME = "vakedit_projects.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE projects ADD COLUMN remoteId TEXT")
                connection.execSQL("ALTER TABLE projects ADD COLUMN remoteVersion INTEGER")
                connection.execSQL("ALTER TABLE projects ADD COLUMN isDirty INTEGER NOT NULL DEFAULT 1")
                connection.execSQL("ALTER TABLE projects ADD COLUMN lastSyncedAtEpochMs INTEGER")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS saved_text_styles (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        fontId TEXT NOT NULL,
                        fontSizeSp REAL NOT NULL,
                        letterSpacingEm REAL NOT NULL,
                        lineHeightMultiplier REAL NOT NULL,
                        alignment TEXT NOT NULL,
                        textColorArgb INTEGER NOT NULL,
                        borderColorArgb INTEGER,
                        hasShadow INTEGER NOT NULL,
                        opacity REAL NOT NULL,
                        scale REAL NOT NULL,
                        defaultTrackLane INTEGER NOT NULL,
                        animationPreset TEXT,
                        updatedAtEpochMs INTEGER NOT NULL,
                        isSynced INTEGER NOT NULL DEFAULT 0,
                        isDeleted INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS project_snapshots (
                        id TEXT NOT NULL PRIMARY KEY,
                        projectId TEXT NOT NULL,
                        label TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        isAutoSave INTEGER NOT NULL,
                        projectJson TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS project_templates (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        description TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        aspectRatioName TEXT NOT NULL,
                        clipSlots INTEGER NOT NULL,
                        serializedProjectJson TEXT NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE projects ADD COLUMN folderId TEXT NOT NULL DEFAULT 'default'")
                connection.execSQL("ALTER TABLE projects ADD COLUMN deletedAtEpochMs INTEGER")
                connection.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS project_folders (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        createdAtEpochMs INTEGER NOT NULL,
                        isSystem INTEGER NOT NULL DEFAULT 0,
                        colorHex INTEGER NOT NULL DEFAULT 4286216447
                    )
                    """.trimIndent()
                )
            }
        }
    }
}

@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object VakEditDatabaseConstructor : RoomDatabaseConstructor<VakEditDatabase> {
    override fun initialize(): VakEditDatabase
}

expect class DatabaseFactory {
    fun createBuilder(): RoomDatabase.Builder<VakEditDatabase>
}

fun buildVakEditDatabase(factory: DatabaseFactory): VakEditDatabase =
    factory.createBuilder()
        .addMigrations(
            VakEditDatabase.MIGRATION_1_2,
            VakEditDatabase.MIGRATION_2_3,
            VakEditDatabase.MIGRATION_3_4
        )
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
