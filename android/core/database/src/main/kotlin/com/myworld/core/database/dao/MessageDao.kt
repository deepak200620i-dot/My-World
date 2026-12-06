package com.myworld.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.myworld.core.database.entity.LocalMessageEntity
import com.myworld.core.database.entity.SyncCursorEntity

@Dao
interface MessageDao {

    @Query(
        """
        SELECT * FROM local_messages
        WHERE coupleId = :coupleId
        ORDER BY COALESCE(serverSequence, 9223372036854775807) DESC, createdAtEpochMs DESC
        """,
    )
    fun pagingMessages(coupleId: String): PagingSource<Int, LocalMessageEntity>

    @Query(
        """
        SELECT * FROM local_messages
        WHERE coupleId = :coupleId AND syncState IN ('PENDING', 'FAILED') AND nextRetryAtEpochMs <= :nowEpochMs
        ORDER BY createdAtEpochMs ASC
        LIMIT :limit
        """,
    )
    suspend fun pendingOutbox(
        coupleId: String,
        nowEpochMs: Long,
        limit: Int = 25,
    ): List<LocalMessageEntity>

    @Query("SELECT * FROM local_messages WHERE clientMessageId = :clientMessageId LIMIT 1")
    suspend fun findByClientId(clientMessageId: String): LocalMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<LocalMessageEntity>)

    @Query("SELECT lastSequence FROM sync_cursors WHERE coupleId = :coupleId AND streamName = :streamName")
    suspend fun getCursor(coupleId: String, streamName: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCursor(cursor: SyncCursorEntity)
}
