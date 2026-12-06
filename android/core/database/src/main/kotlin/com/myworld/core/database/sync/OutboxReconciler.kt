package com.myworld.core.database.sync

import com.myworld.core.model.ChatMessage
import com.myworld.core.model.MessageSyncState

/**
 * Pure M0 validation spike for client-side message reconciliation:
 * - Deduplicates incoming server messages against local outbox entries by `clientMessageId`.
 * - Prevents state regression (e.g., READ never regresses to SENT on out-of-order events).
 * - Advances the monotonic sync cursor safely.
 */
object OutboxReconciler {

    data class ReconciliationResult(
        val mergedMessages: List<ChatMessage>,
        val nextCursorSequence: Long,
    )

    fun reconcile(
        localExisting: List<ChatMessage>,
        remoteBatch: List<ChatMessage>,
        currentCursorSequence: Long,
    ): ReconciliationResult {
        val byClientId = LinkedHashMap<String, ChatMessage>(localExisting.size + remoteBatch.size)
        for (local in localExisting) {
            byClientId[local.clientMessageId] = local
        }

        var highestSeq = currentCursorSequence
        for (remote in remoteBatch) {
            val seq = remote.serverSequence
            if (seq != null && seq > highestSeq) {
                highestSeq = seq
            }

            val existing = byClientId[remote.clientMessageId]
            byClientId[remote.clientMessageId] = if (existing == null) {
                remote
            } else {
                mergeMessage(existing = existing, incoming = remote)
            }
        }

        val sorted = byClientId.values.sortedWith(
            compareBy<ChatMessage> { it.serverSequence ?: Long.MAX_VALUE }
                .thenBy { it.createdAtEpochMs },
        )

        return ReconciliationResult(
            mergedMessages = sorted,
            nextCursorSequence = highestSeq,
        )
    }

    private fun mergeMessage(
        existing: ChatMessage,
        incoming: ChatMessage,
    ): ChatMessage {
        val resolvedState: MessageSyncState = if (existing.syncState.canUpgradeTo(incoming.syncState)) {
            incoming.syncState
        } else {
            existing.syncState
        }
        val wipedBody = if (resolvedState == MessageSyncState.DELETED_FOR_EVERYONE) null else (incoming.body ?: existing.body)
        return existing.copy(
            serverMessageId = incoming.serverMessageId ?: existing.serverMessageId,
            serverSequence = incoming.serverSequence ?: existing.serverSequence,
            body = wipedBody,
            syncState = resolvedState,
            deliveredAtEpochMs = incoming.deliveredAtEpochMs ?: existing.deliveredAtEpochMs,
            readAtEpochMs = incoming.readAtEpochMs ?: existing.readAtEpochMs,
        )
    }
}
