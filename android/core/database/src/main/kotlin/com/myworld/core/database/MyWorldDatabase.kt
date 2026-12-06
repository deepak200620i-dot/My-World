package com.myworld.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.myworld.core.database.dao.MessageDao
import com.myworld.core.database.entity.LocalMessageEntity
import com.myworld.core.database.entity.SyncCursorEntity

@Database(
    entities = [
        LocalMessageEntity::class,
        SyncCursorEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MyWorldDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
}
