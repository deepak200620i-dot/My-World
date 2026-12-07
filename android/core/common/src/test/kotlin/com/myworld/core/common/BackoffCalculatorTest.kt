package com.myworld.core.common

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BackoffCalculatorTest {

    @Test
    fun `nextDelayMs stays within bounded jittered exponential window`() {
        val random = Random(42)
        val attempt0 = BackoffCalculator.nextDelayMs(attempt = 0, baseDelayMs = 1_000L, maxDelayMs = 60_000L, random = random)
        assertTrue(attempt0 in 500L..1_000L)

        val attempt4 = BackoffCalculator.nextDelayMs(attempt = 4, baseDelayMs = 1_000L, maxDelayMs = 60_000L, random = random)
        assertTrue(attempt4 in 8_000L..16_000L)

        val attempt10 = BackoffCalculator.nextDelayMs(attempt = 10, baseDelayMs = 1_000L, maxDelayMs = 60_000L, random = random)
        assertTrue(attempt10 in 30_000L..60_000L)
    }
}
