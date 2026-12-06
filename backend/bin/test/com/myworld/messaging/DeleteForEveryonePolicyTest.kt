package com.myworld.messaging

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant

class DeleteForEveryonePolicyTest {

    private val t0 = Instant.parse("2026-12-06T12:00:00Z")

    @Test
    fun `unread message can be deleted anytime by sender`() {
        val result = DeleteForEveryonePolicy.evaluate(
            isSender = true,
            alreadyDeletedForEveryone = false,
            deliveredAt = t0,
            readAt = null,
            readReceiptsEnabled = true,
            now = t0.plusSeconds(3600),
        )
        assertEquals(DeleteForEveryonePolicy.Decision.ALLOWED, result)
    }

    @Test
    fun `message read less than or equal to 10 minutes ago can be deleted`() {
        val readAt = t0.plusSeconds(30)
        val result = DeleteForEveryonePolicy.evaluate(
            isSender = true,
            alreadyDeletedForEveryone = false,
            deliveredAt = t0,
            readAt = readAt,
            readReceiptsEnabled = true,
            now = readAt.plusSeconds(600),
        )
        assertEquals(DeleteForEveryonePolicy.Decision.ALLOWED, result)
    }

    @Test
    fun `message read more than 10 minutes ago is rejected`() {
        val readAt = t0.plusSeconds(30)
        val result = DeleteForEveryonePolicy.evaluate(
            isSender = true,
            alreadyDeletedForEveryone = false,
            deliveredAt = t0,
            readAt = readAt,
            readReceiptsEnabled = true,
            now = readAt.plusSeconds(601),
        )
        assertEquals(DeleteForEveryonePolicy.Decision.DENIED_WINDOW_EXPIRED, result)
    }

    @Test
    fun `when read receipts disabled, fallback uses delivered_at plus 10 minutes`() {
        val result = DeleteForEveryonePolicy.evaluate(
            isSender = true,
            alreadyDeletedForEveryone = false,
            deliveredAt = t0,
            readAt = null,
            readReceiptsEnabled = false,
            now = t0.plusSeconds(601),
        )
        assertEquals(DeleteForEveryonePolicy.Decision.DENIED_WINDOW_EXPIRED, result)
    }

    @Test
    fun `non-sender cannot delete message for everyone`() {
        val result = DeleteForEveryonePolicy.evaluate(
            isSender = false,
            alreadyDeletedForEveryone = false,
            deliveredAt = null,
            readAt = null,
            readReceiptsEnabled = true,
            now = t0,
        )
        assertEquals(DeleteForEveryonePolicy.Decision.DENIED_NOT_SENDER, result)
    }
}
