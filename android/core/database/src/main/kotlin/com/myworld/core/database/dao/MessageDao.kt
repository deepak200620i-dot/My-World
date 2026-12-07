package com.myworld.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.myworld.core.database.entity.LocalMessageEntity
import com.myworld.core.database.entity.SyncCursorEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Query(
        """
        SELECT * FROM local_messages
        WHERE coupleId = :coupleId AND hiddenLocally = 0
        ORDER BY CASE WHEN serverSequence IS NULL THEN 1 ELSE 0 END DESC,
                 COALESCE(serverSequence, 0) DESC,
                 createdAtEpochMs DESC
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

    @Query(
        """
        SELECT * FROM local_messages
        WHERE syncState IN ('PENDING', 'FAILED') AND nextRetryAtEpochMs <= :nowEpochMs
        ORDER BY createdAtEpochMs ASC
        LIMIT :limit
        """,
    )
    suspend fun allPendingOutbox(
        nowEpochMs: Long,
        limit: Int = 25,
    ): List<LocalMessageEntity>

    @Query("SELECT * FROM local_messages WHERE clientMessageId = :clientMessageId LIMIT 1")
    suspend fun findByClientId(clientMessageId: String): LocalMessageEntity?

    @Query("SELECT * FROM local_messages WHERE serverMessageId = :serverMessageId LIMIT 1")
    suspend fun findByServerId(serverMessageId: String): LocalMessageEntity?

    @Query("SELECT MIN(serverSequence) FROM local_messages WHERE coupleId = :coupleId AND serverSequence IS NOT NULL")
    suspend fun oldestServerSequence(coupleId: String): Long?

    @Query("SELECT MAX(serverSequence) FROM local_messages WHERE coupleId = :coupleId AND serverSequence IS NOT NULL")
    suspend fun latestServerSequence(coupleId: String): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(message: LocalMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: LocalMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<LocalMessageEntity>)

    @Query(
        """
        UPDATE local_messages
        SET syncState = :syncState, retryCount = :retryCount, nextRetryAtEpochMs = :nextRetryAtEpochMs
        WHERE clientMessageId = :clientMessageId
        """,
    )
    suspend fun updateOutboxRetry(
        clientMessageId: String,
        syncState: String,
        retryCount: Int,
        nextRetryAtEpochMs: Long,
    )

    @Query(
        """
        UPDATE local_messages
        SET deliveredAtEpochMs = COALESCE(deliveredAtEpochMs, :deliveredAt),
            readAtEpochMs = COALESCE(:readAt, readAtEpochMs),
            syncState = CASE
                WHEN syncState = 'DELETED_FOR_EVERYONE' THEN syncState
                WHEN :readAt IS NOT NULL THEN 'READ'
                WHEN syncState IN ('PENDING', 'SENDING', 'SENT') THEN 'DELIVERED'
                ELSE syncState
            END
        WHERE serverMessageId IN (:serverMessageIds)
        """,
    )
    suspend fun applyReceiptUpgrade(
        serverMessageIds: List<String>,
        deliveredAt: Long,
        readAt: Long?,
    )

    @Query(
        """
        UPDATE local_messages
        SET body = NULL,
            replyPreviewBody = NULL,
            localMediaUri = NULL,
            mediaObjectId = NULL,
            stickerId = NULL,
            syncState = 'DELETED_FOR_EVERYONE',
            deletedForEveryoneAtEpochMs = :deletedAtEpochMs
        WHERE serverMessageId = :serverMessageId
        """,
    )
    suspend fun markDeletedForEveryone(serverMessageId: String, deletedAtEpochMs: Long)

    @Query("UPDATE local_messages SET uploadProgress = :progress WHERE clientMessageId = :clientMessageId")
    suspend fun updateUploadProgress(clientMessageId: String, progress: Int?)

    @Query("UPDATE local_messages SET hiddenLocally = 1 WHERE clientMessageId = :clientMessageId")
    suspend fun hideLocally(clientMessageId: String)

    @Query("SELECT lastSequence FROM sync_cursors WHERE coupleId = :coupleId AND streamName = :streamName")
    suspend fun getCursor(coupleId: String, streamName: String): Long?

    @Query("SELECT * FROM sync_cursors WHERE coupleId = :coupleId AND streamName = :streamName LIMIT 1")
    fun observeCursor(coupleId: String, streamName: String): Flow<SyncCursorEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveCursor(cursor: SyncCursorEntity)

    @Transaction
    suspend fun commitRemoteSync(
        messages: List<LocalMessageEntity>,
        coupleId: String,
        streamName: String,
        nextSequence: Long,
        nowEpochMs: Long,
    ) {
        if (messages.isNotEmpty()) {
            upsertAll(messages)
        }
        saveCursor(
            SyncCursorEntity(
                coupleId = coupleId,
                streamName = streamName,
                lastSequence = nextSequence,
                updatedAtEpochMs = nowEpochMs,
            ),
        )
    }

    @Query("DELETE FROM local_messages WHERE coupleId = :coupleId")
    suspend fun clearMessagesForCouple(coupleId: String)
}
