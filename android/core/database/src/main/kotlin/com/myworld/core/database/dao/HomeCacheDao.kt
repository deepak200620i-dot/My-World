package com.myworld.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.myworld.core.database.entity.CachedCalendarEventEntity
import com.myworld.core.database.entity.CachedCoupleEntity
import com.myworld.core.database.entity.CachedGameSessionEntity
import com.myworld.core.database.entity.CachedMoodEntity
import com.myworld.core.database.entity.CachedVirtualDateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HomeCacheDao {

    @Query("SELECT * FROM cached_couple_state LIMIT 1")
    fun observeCouple(): Flow<CachedCoupleEntity?>

    @Query("SELECT * FROM cached_couple_state LIMIT 1")
    suspend fun getCouple(): CachedCoupleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCouple(entity: CachedCoupleEntity)

    @Query("DELETE FROM cached_couple_state")
    suspend fun clearCouple()

    @Query("SELECT * FROM cached_moods WHERE coupleId = :coupleId")
    fun observeMoods(coupleId: String): Flow<List<CachedMoodEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMoods(moods: List<CachedMoodEntity>)

    @Query("DELETE FROM cached_moods WHERE coupleId = :coupleId AND userId = :userId")
    suspend fun deleteMood(coupleId: String, userId: String)

    @Query("DELETE FROM cached_moods WHERE coupleId = :coupleId")
    suspend fun clearMoodsForCouple(coupleId: String)

    @Query("SELECT * FROM cached_calendar_events WHERE coupleId = :coupleId")
    fun observeCalendarEvents(coupleId: String): Flow<List<CachedCalendarEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCalendarEvents(events: List<CachedCalendarEventEntity>)

    @Query("DELETE FROM cached_calendar_events WHERE coupleId = :coupleId")
    suspend fun clearCalendarEventsForCouple(coupleId: String)

    @Transaction
    suspend fun replaceCalendarEvents(coupleId: String, events: List<CachedCalendarEventEntity>) {
        clearCalendarEventsForCouple(coupleId)
        if (events.isNotEmpty()) insertCalendarEvents(events)
    }

    @Query("SELECT * FROM cached_virtual_dates WHERE coupleId = :coupleId ORDER BY scheduledAtEpochMs DESC")
    fun observeVirtualDates(coupleId: String): Flow<List<CachedVirtualDateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVirtualDates(dates: List<CachedVirtualDateEntity>)

    @Query("DELETE FROM cached_virtual_dates WHERE coupleId = :coupleId")
    suspend fun clearVirtualDatesForCouple(coupleId: String)

    @Transaction
    suspend fun replaceVirtualDates(coupleId: String, dates: List<CachedVirtualDateEntity>) {
        clearVirtualDatesForCouple(coupleId)
        if (dates.isNotEmpty()) insertVirtualDates(dates)
    }

    @Query("SELECT * FROM cached_game_sessions WHERE coupleId = :coupleId ORDER BY updatedAtEpochMs DESC")
    fun observeGameSessions(coupleId: String): Flow<List<CachedGameSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameSession(session: CachedGameSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGameSessions(sessions: List<CachedGameSessionEntity>)

    @Query("DELETE FROM cached_game_sessions WHERE coupleId = :coupleId")
    suspend fun clearGameSessionsForCouple(coupleId: String)

    @Transaction
    suspend fun replaceGameSessions(coupleId: String, sessions: List<CachedGameSessionEntity>) {
        clearGameSessionsForCouple(coupleId)
        if (sessions.isNotEmpty()) insertGameSessions(sessions)
    }
}
