package com.myworld.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.myworld.core.database.dao.HomeCacheDao
import com.myworld.core.database.dao.MessageDao
import com.myworld.core.database.entity.CachedCalendarEventEntity
import com.myworld.core.database.entity.CachedCoupleEntity
import com.myworld.core.database.entity.CachedGameSessionEntity
import com.myworld.core.database.entity.CachedMoodEntity
import com.myworld.core.database.entity.CachedVirtualDateEntity
import com.myworld.core.database.entity.LocalMessageEntity
import com.myworld.core.database.entity.SyncCursorEntity

@Database(
    entities = [
        LocalMessageEntity::class,
        SyncCursorEntity::class,
        CachedCoupleEntity::class,
        CachedMoodEntity::class,
        CachedCalendarEventEntity::class,
        CachedVirtualDateEntity::class,
        CachedGameSessionEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class MyWorldDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun homeCacheDao(): HomeCacheDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_couple_state` (
                        `coupleId` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`coupleId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_moods` (
                        `coupleId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `moodCode` TEXT NOT NULL,
                        `optionalText` TEXT,
                        `expiresAtIso` TEXT,
                        `updatedAtIso` TEXT NOT NULL,
                        PRIMARY KEY(`coupleId`, `userId`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `replyToMessageId` TEXT")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `replyPreviewBody` TEXT")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `hiddenLocally` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `deletedForEveryoneAtEpochMs` INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `localMediaUri` TEXT")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `mimeType` TEXT")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `fileName` TEXT")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `sizeBytes` INTEGER")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `durationMs` INTEGER")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `uploadProgress` INTEGER")
                db.execSQL("ALTER TABLE `local_messages` ADD COLUMN `stickerId` TEXT")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_calendar_events` (
                        `id` TEXT NOT NULL,
                        `coupleId` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_virtual_dates` (
                        `id` TEXT NOT NULL,
                        `coupleId` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `scheduledAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_game_sessions` (
                        `id` TEXT NOT NULL,
                        `coupleId` TEXT NOT NULL,
                        `gameType` TEXT NOT NULL,
                        `stateVersion` INTEGER NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `updatedAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
            }
        }
    }
}
