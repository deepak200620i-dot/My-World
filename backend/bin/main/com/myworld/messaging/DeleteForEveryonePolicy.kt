package com.myworld.messaging

import java.time.Duration
import java.time.Instant

/**
 * Enforces owner policy PD-08:
 * - Only the original sender may delete a message for everyone.
 * - Allowed anytime while unread; once seen (`readAt`), allowed for at most 10 minutes.
 * - If the recipient disabled read receipts (`readAt == null` while `deliveredAt != null`),
 *   falls back to `deliveredAt + 10 minutes` so the window remains deterministic.
 */
object DeleteForEveryonePolicy {

    val MAX_WINDOW_AFTER_SEEN: Duration = Duration.ofMinutes(10)

    enum class Decision {
        ALLOWED,
        DENIED_NOT_SENDER,
        DENIED_ALREADY_DELETED,
        DENIED_WINDOW_EXPIRED,
    }

    fun evaluate(
        isSender: Boolean,
        alreadyDeletedForEveryone: Boolean,
        deliveredAt: Instant?,
        readAt: Instant?,
        readReceiptsEnabled: Boolean,
        now: Instant,
    ): Decision {
        if (!isSender) return Decision.DENIED_NOT_SENDER
        if (alreadyDeletedForEveryone) return Decision.DENIED_ALREADY_DELETED

        val referenceInstant = when {
            readAt != null -> readAt
            !readReceiptsEnabled && deliveredAt != null -> deliveredAt
            else -> return Decision.ALLOWED
        }

        val deadline = referenceInstant.plus(MAX_WINDOW_AFTER_SEEN)
        return if (!now.isAfter(deadline)) {
            Decision.ALLOWED
        } else {
            Decision.DENIED_WINDOW_EXPIRED
        }
    }
}
