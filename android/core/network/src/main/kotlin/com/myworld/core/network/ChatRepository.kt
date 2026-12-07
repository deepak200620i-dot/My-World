package com.myworld.core.network

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.myworld.core.common.BackoffCalculator
import com.myworld.core.database.dao.MessageDao
import com.myworld.core.database.entity.LocalMessageEntity
import com.myworld.core.database.entity.SyncCursorEntity
import com.myworld.core.model.ChatMessage
import com.myworld.core.model.DeleteMessageScope
import com.myworld.core.model.MessageSyncState
import com.myworld.core.model.MessageType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

interface OutboxWorkTrigger {
    fun scheduleOutboxFlush()
    fun scheduleMessageSync(coupleId: String)
}

@Singleton
class ChatRepository @Inject constructor(
    private val api: MyWorldApiClient,
    private val messageDao: MessageDao,
    private val outboxWorkTrigger: OutboxWorkTrigger,
) {
    fun pagingMessages(coupleId: String): Flow<PagingData<ChatMessage>> {
        return Pager(
            config = PagingConfig(
                pageSize = 30,
                prefetchDistance = 10,
                maxSize = 150,
                enablePlaceholders = false,
            ),
            pagingSourceFactory = { messageDao.pagingMessages(coupleId) },
        ).flow.map { pagingData ->
            pagingData.map { it.toDomain() }
        }
    }

    fun observeLastSyncEpochMs(coupleId: String): Flow<Long?> {
        return messageDao.observeCursor(coupleId, STREAM_MESSAGES).map { it?.updatedAtEpochMs }
    }

    suspend fun sendTextMessage(
        coupleId: String,
        senderId: String,
        body: String,
        replyToMessageId: String? = null,
        replyPreviewBody: String? = null,
    ) {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return
        val clientMessageId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val pending = LocalMessageEntity(
            clientMessageId = clientMessageId,
            serverMessageId = null,
            coupleId = coupleId,
            senderId = senderId,
            serverSequence = null,
            messageType = MessageType.TEXT.name,
            body = trimmed,
            mediaObjectId = null,
            replyToMessageId = replyToMessageId,
            replyPreviewBody = replyPreviewBody?.take(120),
            hiddenLocally = false,
            syncState = MessageSyncState.PENDING.name,
            retryCount = 0,
            nextRetryAtEpochMs = now,
            createdAtEpochMs = now,
            deliveredAtEpochMs = null,
            readAtEpochMs = null,
        )
        messageDao.insertIfAbsent(pending)
        attemptSendSingle(pending)
    }

    suspend fun retryMessage(clientMessageId: String) {
        val existing = messageDao.findByClientId(clientMessageId) ?: return
        val now = System.currentTimeMillis()
        messageDao.updateOutboxRetry(
            clientMessageId = clientMessageId,
            syncState = MessageSyncState.PENDING.name,
            retryCount = existing.retryCount,
            nextRetryAtEpochMs = now,
        )
        attemptSendSingle(existing.copy(syncState = MessageSyncState.PENDING.name, nextRetryAtEpochMs = now))
    }

    suspend fun flushAllPendingOutbox(): Boolean {
        val now = System.currentTimeMillis()
        val pending = messageDao.allPendingOutbox(nowEpochMs = now, limit = 25)
        var allSucceeded = true
        for (item in pending) {
            if (!attemptSendSingle(item)) {
                allSucceeded = false
            }
        }
        return allSucceeded
    }

    private suspend fun attemptSendSingle(item: LocalMessageEntity): Boolean {
        return runCatching {
            val dto = api.sendTextMessage(
                coupleId = item.coupleId,
                clientMessageId = item.clientMessageId,
                body = item.body.orEmpty(),
                replyToMessageId = item.replyToMessageId,
            )
            messageDao.upsert(dto.toEntity(replyPreviewBody = item.replyPreviewBody))
        }.fold(
            onSuccess = { true },
            onFailure = { err ->
                if (err is ApiException && err.httpStatus in 400..499 && err.httpStatus != 429) {
                    messageDao.updateOutboxRetry(
                        clientMessageId = item.clientMessageId,
                        syncState = MessageSyncState.FAILED.name,
                        retryCount = item.retryCount + 1,
                        nextRetryAtEpochMs = Long.MAX_VALUE,
                    )
                } else {
                    val delay = BackoffCalculator.nextDelayMs(attempt = item.retryCount)
                    messageDao.updateOutboxRetry(
                        clientMessageId = item.clientMessageId,
                        syncState = MessageSyncState.PENDING.name,
                        retryCount = item.retryCount + 1,
                        nextRetryAtEpochMs = System.currentTimeMillis() + delay,
                    )
                    outboxWorkTrigger.scheduleOutboxFlush()
                }
                false
            },
        )
    }

    /**
     * Cursor-based forward reconciliation. Persists to Room BEFORE acknowledging delivery.
     */
    suspend fun syncForward(coupleId: String, myUserId: String) {
        var cursor = messageDao.getCursor(coupleId, STREAM_MESSAGES) ?: 0L
        var keepPaging = true
        while (keepPaging) {
            val page = api.syncMessagesAfter(coupleId = coupleId, afterSeq = cursor, limit = 50)
            val entities = page.messages.map { dto ->
                val existing = messageDao.findByClientId(dto.clientMessageId)
                dto.toEntity(replyPreviewBody = existing?.replyPreviewBody)
            }
            val nextCursor = page.messages.maxOfOrNull { it.serverSequence } ?: cursor
            messageDao.commitRemoteSync(
                messages = entities,
                coupleId = coupleId,
                streamName = STREAM_MESSAGES,
                nextSequence = nextCursor,
                nowEpochMs = System.currentTimeMillis(),
            )
            val toAckDelivered = page.messages
                .filter { it.senderId != myUserId && it.deliveredAt == null }
                .map { it.id }
            if (toAckDelivered.isNotEmpty()) {
                runCatching { api.ackDelivered(coupleId, toAckDelivered) }
            }
            cursor = nextCursor
            keepPaging = page.hasMore && page.messages.isNotEmpty()
        }
    }

    suspend fun loadOlderHistory(coupleId: String): Boolean {
        val oldestSeq = messageDao.oldestServerSequence(coupleId)
        val page = api.historyMessagesBefore(coupleId = coupleId, beforeSeq = oldestSeq, limit = 30)
        if (page.messages.isNotEmpty()) {
            val entities = page.messages.map { dto ->
                val existing = messageDao.findByClientId(dto.clientMessageId)
                dto.toEntity(replyPreviewBody = existing?.replyPreviewBody)
            }
            messageDao.upsertAll(entities)
        }
        return page.hasMore
    }

    suspend fun markMessagesRead(coupleId: String, serverMessageIds: List<String>) {
        if (serverMessageIds.isEmpty()) return
        runCatching {
            api.ackRead(coupleId, serverMessageIds)
            val now = System.currentTimeMillis()
            messageDao.applyReceiptUpgrade(serverMessageIds, deliveredAt = now, readAt = now)
        }
    }

    suspend fun deleteMessage(
        coupleId: String,
        message: ChatMessage,
        scope: DeleteMessageScope,
    ) {
        val serverId = message.serverMessageId
        if (serverId == null) {
            if (scope == DeleteMessageScope.SELF) {
                messageDao.hideLocally(message.clientMessageId)
            }
            return
        }
        api.deleteMessage(coupleId, serverId, scope)
        if (scope == DeleteMessageScope.SELF) {
            messageDao.hideLocally(message.clientMessageId)
        } else {
            messageDao.markDeletedForEveryone(serverId, System.currentTimeMillis())
        }
    }

    suspend fun handleRealtimeEvent(
        coupleId: String,
        myUserId: String,
        event: CoupleRealtimeEvent,
    ) {
        when (event) {
            is CoupleRealtimeEvent.MessageCreated -> {
                val dto = event.message
                val existing = messageDao.findByClientId(dto.clientMessageId)
                val entity = dto.toEntity(replyPreviewBody = existing?.replyPreviewBody)
                val currentCursor = messageDao.getCursor(coupleId, STREAM_MESSAGES) ?: 0L
                messageDao.commitRemoteSync(
                    messages = listOf(entity),
                    coupleId = coupleId,
                    streamName = STREAM_MESSAGES,
                    nextSequence = maxOf(currentCursor, dto.serverSequence),
                    nowEpochMs = System.currentTimeMillis(),
                )
                if (dto.senderId != myUserId && dto.deliveredAt == null) {
                    runCatching { api.ackDelivered(coupleId, listOf(dto.id)) }
                }
            }
            is CoupleRealtimeEvent.MessageReceipt -> {
                val deliveredMs = event.deliveredAt?.let(::parseIso) ?: System.currentTimeMillis()
                val readMs = event.readAt?.let(::parseIso)
                messageDao.applyReceiptUpgrade(event.messageIds, deliveredMs, readMs)
            }
            is CoupleRealtimeEvent.MessageDeleted -> {
                messageDao.markDeletedForEveryone(event.messageId, parseIso(event.deletedAt))
            }
            else -> Unit
        }
    }

    private fun ChatMessageDto.toEntity(replyPreviewBody: String?): LocalMessageEntity {
        val deletedMs = deletedForEveryoneAt?.let(::parseIso)
        val deliveredMs = deliveredAt?.let(::parseIso)
        val readMs = readAt?.let(::parseIso)
        val state = when {
            deletedMs != null -> MessageSyncState.DELETED_FOR_EVERYONE
            readMs != null -> MessageSyncState.READ
            deliveredMs != null -> MessageSyncState.DELIVERED
            else -> MessageSyncState.SENT
        }
        return LocalMessageEntity(
            clientMessageId = clientMessageId,
            serverMessageId = id,
            coupleId = coupleId,
            senderId = senderId,
            serverSequence = serverSequence,
            messageType = messageType,
            body = if (deletedMs != null) null else body,
            mediaObjectId = mediaObjectId,
            replyToMessageId = replyToMessageId,
            replyPreviewBody = if (deletedMs != null) null else replyPreviewBody,
            hiddenLocally = false,
            syncState = state.name,
            retryCount = 0,
            nextRetryAtEpochMs = 0L,
            createdAtEpochMs = parseIso(createdAt),
            deliveredAtEpochMs = deliveredMs,
            readAtEpochMs = readMs,
            deletedForEveryoneAtEpochMs = deletedMs,
        )
    }

    private fun LocalMessageEntity.toDomain(): ChatMessage = ChatMessage(
        clientMessageId = clientMessageId,
        serverMessageId = serverMessageId,
        coupleId = coupleId,
        senderId = senderId,
        serverSequence = serverSequence,
        type = runCatching { MessageType.valueOf(messageType) }.getOrDefault(MessageType.TEXT),
        body = body,
        replyToMessageId = replyToMessageId,
        replyPreviewBody = replyPreviewBody,
        syncState = runCatching { MessageSyncState.valueOf(syncState) }.getOrDefault(MessageSyncState.PENDING),
        createdAtEpochMs = createdAtEpochMs,
        deliveredAtEpochMs = deliveredAtEpochMs,
        readAtEpochMs = readAtEpochMs,
        deletedForEveryoneAtEpochMs = deletedForEveryoneAtEpochMs,
    )

    private fun parseIso(iso: String): Long =
        runCatching { Instant.parse(iso).toEpochMilli() }.getOrDefault(System.currentTimeMillis())

    companion object {
        const val STREAM_MESSAGES = "MESSAGES"
    }
}
