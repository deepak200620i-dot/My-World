package com.myworld.core.common

import kotlin.math.min
import kotlin.random.Random

/**
 * Computes exponential backoff with full jitter for message outbox and WebSocket reconnect retries.
 */
object BackoffCalculator {
    fun nextDelayMs(
        attempt: Int,
        baseDelayMs: Long = 1_000L,
        maxDelayMs: Long = 60_000L,
        random: Random = Random.Default,
    ): Long {
        require(attempt >= 0) { "attempt must be non-negative" }
        val shift = min(attempt, 10)
        val exponential = min(maxDelayMs, baseDelayMs * (1L shl shift))
        return random.nextLong(from = exponential / 2, until = exponential + 1)
    }
}
