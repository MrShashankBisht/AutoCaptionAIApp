package com.weshot.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase

actual class DatabaseFactory(
    private val context: Context
) {
    actual fun createBuilder(): RoomDatabase.Builder<WeshotDatabase> {
        val appContext = context.applicationContext
        val dbFile = appContext.getDatabasePath(WeshotDatabase.DATABASE_NAME)
        return Room.databaseBuilder<WeshotDatabase>(
            context = appContext,
            name = dbFile.absolutePath
        )
    }
}
