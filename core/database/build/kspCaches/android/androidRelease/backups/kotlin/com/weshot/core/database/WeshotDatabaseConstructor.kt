package com.weshot.core.database

import androidx.room.RoomDatabaseConstructor

public actual object WeshotDatabaseConstructor : RoomDatabaseConstructor<WeshotDatabase> {
  actual override fun initialize(): WeshotDatabase = com.weshot.core.database.WeshotDatabase_Impl()
}
