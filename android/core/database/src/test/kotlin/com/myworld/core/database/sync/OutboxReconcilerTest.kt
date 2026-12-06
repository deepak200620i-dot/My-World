package com.myworld.core.database.sync

import com.myworld.core.model.ChatMessage
import com.myworld.core.model.MessageSyncState
import com.myworld.core.model.MessageType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OutboxReconcilerTest {

    @Test
    fun `reconcile deduplicates pending outbox item and advances cursor`() {
        val pending = ChatMessage(
            clientMessageId = "c-1",
            serverMessageId = null,
            coupleId = "couple-1",
            senderId = "user-a",
            serverSequence = null,
            type = MessageType.TEXT,
            body = "Miss you",
            syncState = MessageSyncState.PENDING,
            createdAtEpochMs = 1_000L,
        )
        val serverAcked = pending.copy(
            serverMessageId = "s-1",
            serverSequence = 42L,
            syncState = MessageSyncState.SENT,
        )
        val partnerMsg = ChatMessage(
            clientMessageId = "c-2",
            serverMessageId = "s-2",
            coupleId = "couple-1",
            senderId = "user-b",
            serverSequence = 43L,
            type = MessageType.TEXT,
            body = "Miss you too",
            syncState = MessageSyncState.DELIVERED,
            createdAtEpochMs = 2_000L,
        )

        val result = OutboxReconciler.reconcile(
            localExisting = listOf(pending),
            remoteBatch = listOf(serverAcked, partnerMsg),
            currentCursorSequence = 41L,
        )

        assertEquals(2, result.mergedMessages.size)
        assertEquals(43L, result.nextCursorSequence)
        assertEquals(MessageSyncState.SENT, result.mergedMessages[0].syncState)
        assertEquals(42L, result.mergedMessages[0].serverSequence)
    }

    @Test
    fun `reconcile prevents state regression from READ back to SENT and wipes deleted body`() {
        val readMsg = ChatMessage(
            clientMessageId = "c-1",
            serverMessageId = "s-1",
            coupleId = "couple-1",
            senderId = "user-a",
            serverSequence = 10L,
            type = MessageType.TEXT,
            body = "Secret",
            syncState = MessageSyncState.READ,
            createdAtEpochMs = 1_000L,
            readAtEpochMs = 1_500L,
        )
        val staleSent = readMsg.copy(syncState = MessageSyncState.SENT, readAtEpochMs = null)

        val afterStale = OutboxReconciler.reconcile(
            localExisting = listOf(readMsg),
            remoteBatch = listOf(staleSent),
            currentCursorSequence = 10L,
        )
        assertEquals(MessageSyncState.READ, afterStale.mergedMessages.single().syncState)

        val deletedEvent = readMsg.copy(
            syncState = MessageSyncState.DELETED_FOR_EVERYONE,
            body = null,
        )
        val afterDelete = OutboxReconciler.reconcile(
            localExisting = afterStale.mergedMessages,
            remoteBatch = listOf(deletedEvent),
            currentCursorSequence = 10L,
        )
        assertEquals(MessageSyncState.DELETED_FOR_EVERYONE, afterDelete.mergedMessages.single().syncState)
        assertNull(afterDelete.mergedMessages.single().body)
    }
}
