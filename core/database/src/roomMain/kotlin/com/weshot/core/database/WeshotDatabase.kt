package com.weshot.core.database

import androidx.room.ConstructedBy
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.RoomDatabaseConstructor
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.weshot.core.database.dao.ProjectDao
import com.weshot.core.database.entity.ProjectEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

@Database(
    entities = [ProjectEntity::class],
    version = 1,
    exportSchema = true
)
@ConstructedBy(WeshotDatabaseConstructor::class)
abstract class WeshotDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao

    companion object {
        const val DATABASE_NAME = "weshot_projects.db"
    }
}

@Suppress("KotlinNoActualForExpect", "NO_ACTUAL_FOR_EXPECT")
expect object WeshotDatabaseConstructor : RoomDatabaseConstructor<WeshotDatabase> {
    override fun initialize(): WeshotDatabase
}

expect class DatabaseFactory {
    fun createBuilder(): RoomDatabase.Builder<WeshotDatabase>
}

fun buildWeshotDatabase(factory: DatabaseFactory): WeshotDatabase =
    factory.createBuilder()
        .setDriver(BundledSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
