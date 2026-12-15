package com.vakedit.core.database

import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

actual class DatabaseFactory {
    @OptIn(ExperimentalForeignApi::class)
    actual fun createBuilder(): RoomDatabase.Builder<VakEditDatabase> {
        val documentDirectory = NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null
        )
        val dirPath = requireNotNull(documentDirectory?.path) {
            "Unable to resolve iOS NSDocumentDirectory"
        }
        val dbFilePath = "$dirPath/${VakEditDatabase.DATABASE_NAME}"
        return Room.databaseBuilder<VakEditDatabase>(name = dbFilePath)
    }
}
