package com.vakedit.core.database

import androidx.room.Room
import androidx.room.RoomDatabase
import java.io.File

actual class DatabaseFactory {
    actual fun createBuilder(): RoomDatabase.Builder<VakEditDatabase> {
        val dbDir = resolveVakEditAppDataDir().apply { mkdirs() }
        val dbFile = File(dbDir, VakEditDatabase.DATABASE_NAME)
        return Room.databaseBuilder<VakEditDatabase>(
            name = dbFile.absolutePath
        )
    }

    companion object {
        /**
         * Resolves the OS-standard application data directory:
         * - macOS: `~/Library/Application Support/VakEdit`
         * - Windows: `%APPDATA%/VakEdit`
         * - Linux: `$XDG_DATA_HOME/VakEdit` or `~/.local/share/VakEdit`
         */
        fun resolveVakEditAppDataDir(): File {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            val userHome = System.getProperty("user.home").orEmpty().ifBlank { "." }
            return when {
                os.contains("mac") -> File(userHome, "Library/Application Support/VakEdit")
                os.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                        ?: File(userHome, "AppData/Roaming").absolutePath
                    File(appData, "VakEdit")
                }
                else -> {
                    val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                        ?: File(userHome, ".local/share").absolutePath
                    File(xdg, "VakEdit")
                }
            }
        }
    }
}
