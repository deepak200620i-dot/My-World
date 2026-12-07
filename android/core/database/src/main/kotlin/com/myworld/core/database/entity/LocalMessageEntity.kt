package com.myworld.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "local_messages",
    indices = [
        Index(value = ["coupleId", "serverSequence"]),
        Index(value = ["serverMessageId"], unique = true),
    ],
)
data class LocalMessageEntity(
    @PrimaryKey
    val clientMessageId: String,
    val serverMessageId: String?,
    val coupleId: String,
    val senderId: String,
    val serverSequence: Long?,
    val messageType: String,
    val body: String?,
    val localMediaUri: String? = null,
    val mediaObjectId: String?,
    val mimeType: String? = null,
    val fileName: String? = null,
    val sizeBytes: Long? = null,
    val durationMs: Long? = null,
    val uploadProgress: Int? = null,
    val stickerId: String? = null,
    val replyToMessageId: String? = null,
    val replyPreviewBody: String? = null,
    val hiddenLocally: Boolean = false,
    val syncState: String,
    val retryCount: Int,
    val nextRetryAtEpochMs: Long,
    val createdAtEpochMs: Long,
    val deliveredAtEpochMs: Long?,
    val readAtEpochMs: Long?,
    val deletedForEveryoneAtEpochMs: Long? = null,
)

@Entity(
    tableName = "sync_cursors",
    primaryKeys = ["coupleId", "streamName"],
)
data class SyncCursorEntity(
    val coupleId: String,
    val streamName: String,
    val lastSequence: Long,
    val updatedAtEpochMs: Long,
)
