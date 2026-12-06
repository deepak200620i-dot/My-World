package com.myworld.shared

import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight fixed-window rate limiter with bounded map cleanup for sensitive auth & invite endpoints.
 */
@Component
class RateLimiter(
    private val clock: Clock = Clock.systemUTC(),
) {
    private data class WindowCounter(
        val windowStartEpochSec: Long,
        var count: Int,
    )

    private val buckets = ConcurrentHashMap<String, WindowCounter>()

    fun checkAllowed(
        key: String,
        maxRequests: Int,
        windowSeconds: Long,
    ) {
        val nowSec = clock.instant().epochSecond
        if (buckets.size > 10_000) {
            buckets.entries.removeIf { nowSec - it.value.windowStartEpochSec >= windowSeconds }
        }
        val allowed = buckets.compute(key) { _, existing ->
            if (existing == null || nowSec - existing.windowStartEpochSec >= windowSeconds) {
                WindowCounter(windowStartEpochSec = nowSec, count = 1)
            } else {
                existing.apply { count += 1 }
            }
        }!!.count <= maxRequests

        if (!allowed) {
            throw RateLimitExceededException()
        }
    }
}
