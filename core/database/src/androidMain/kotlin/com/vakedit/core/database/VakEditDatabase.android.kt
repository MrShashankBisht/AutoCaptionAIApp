package com.vakedit.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

actual class DatabaseFactory(
    private val context: Context
) {
    actual fun createBuilder(): RoomDatabase.Builder<VakEditDatabase> {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(VakEditDatabase.DATABASE_NAME)
        return Room.databaseBuilder<VakEditDatabase>(
            context = appContext,
            name = dbFile.absolutePath
        )
    }
}
