package com.weshot.core.database

import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File

actual class DatabaseFactory {
    actual fun createBuilder(): RoomDatabase.Builder<WeshotDatabase> {
        val dbDir = resolveWeshotAppDataDir().apply { mkdirs() }
        val dbFile = File(dbDir, WeshotDatabase.DATABASE_NAME)
        return Room.databaseBuilder<WeshotDatabase>(
            name = dbFile.absolutePath
        )
    }

    companion object {
        /**
         * Resolves the OS-standard application data directory:
         * - macOS: `~/Library/Application Support/WESHOT`
         * - Windows: `%APPDATA%/WESHOT`
         * - Linux: `$XDG_DATA_HOME/WESHOT` or `~/.local/share/WESHOT`
         */
        fun resolveWeshotAppDataDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val userHome = System.getProperty("user.home").orEmpty().ifBlank { "." }
            return when {
                os.contains("mac") -> File(userHome, "Library/Application Support/WESHOT")
                os.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                        ?: File(userHome, "AppData/Roaming").absolutePath
                    File(appData, "WESHOT")
                }
                else -> {
                    val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(userHome, ".local/share").absolutePath
                    File(xdg, "WESHOT")
                }
            }
        }
    }
}
