package com.myworld.feature.home

import com.myworld.core.model.LoveClockDateMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class LoveClockCalculatorTest {

    @Test
    fun `handles leap year boundary accurately`() {
        val start = Instant.parse("2024-02-28T00:00:00Z")
        val now = Instant.parse("2025-03-01T01:02:03Z")
        val elapsed = LoveClockCalculator.calculate(
            startUtc = start,
            nowUtc = now,
            displayZone = ZoneId.of("UTC"),
            mode = LoveClockDateMode.EXACT_INSTANT,
        )
        assertEquals(1, elapsed.years)
        assertEquals(1, elapsed.days)
        assertEquals(1L, elapsed.hours)
        assertEquals(2L, elapsed.minutes)
        assertEquals(3L, elapsed.seconds)
    }

    @Test
    fun `future relationship start clamps cleanly to zero`() {
        val start = Instant.parse("2027-01-01T00:00:00Z")
        val now = Instant.parse("2026-12-06T00:00:00Z")
        val elapsed = LoveClockCalculator.calculate(
            startUtc = start,
            nowUtc = now,
            displayZone = ZoneId.of("UTC"),
        )
        assertEquals(LoveClockElapsed(0, 0, 0, 0, 0), elapsed)
    }

    @Test
    fun `date-only mode anchors start to midnight in display timezone`() {
        val start = Instant.parse("2026-06-01T15:30:00Z")
        val now = Instant.parse("2026-06-02T03:00:00Z")
        val elapsed = LoveClockCalculator.calculate(
            startUtc = start,
            nowUtc = now,
            displayZone = ZoneId.of("UTC"),
            mode = LoveClockDateMode.DATE_ONLY,
        )
        assertEquals(0, elapsed.years)
        assertEquals(1, elapsed.days)
        assertEquals(3L, elapsed.hours)
    }
}
