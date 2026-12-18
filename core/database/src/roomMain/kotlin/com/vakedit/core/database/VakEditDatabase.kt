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
import com.vakedit.core.database.dao.SavedTextStyleDao
import com.vakedit.core.database.entity.ProjectEntity
import com.vakedit.core.database.entity.SavedTextStyleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

@Database(
    entities = [ProjectEntity::class, SavedTextStyleEntity::class],
    version = 2,
    exportSchema = true
)
@ConstructedBy(VakEditDatabaseConstructor::class)
abstract class VakEditDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun savedTextStyleDao(): SavedTextStyleDao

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
        .addMigrations(VakEditDatabase.MIGRATION_1_2)
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
