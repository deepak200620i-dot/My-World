package com.myworld.feature.together

import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.CalendarOccurrenceHelper
import com.myworld.core.model.RecurrenceRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CalendarOccurrenceHelperTest {

    @Test
    fun `all-day events preserve local date identically across distant timezones`() {
        val anniversary = CalendarEvent(
            id = "e1",
            coupleId = "c1",
            creatorId = "u1",
            updatedBy = null,
            title = "Anniversary",
            description = null,
            allDay = true,
            localDate = "2024-02-29",
            startAtIso = null,
            endAtIso = null,
            recurrenceRule = RecurrenceRule.ANNUAL,
            reminderMinutesBefore = 1440,
            nextOccurrenceDate = null,
            nextOccurrenceAtIso = null,
            version = 1L,
            createdAtIso = "2026-01-01T00:00:00Z",
            updatedAtIso = "2026-01-01T00:00:00Z",
        )

        val today = LocalDate.of(2027, 1, 15)
        val laNext = CalendarOccurrenceHelper.nextOccurrenceDate(anniversary, today, ZoneId.of("America/Los_Angeles"))
        val tokyoNext = CalendarOccurrenceHelper.nextOccurrenceDate(anniversary, today, ZoneId.of("Asia/Tokyo"))

        assertEquals(LocalDate.of(2027, 2, 28), laNext)
        assertEquals(LocalDate.of(2027, 2, 28), tokyoNext)

        // Leap year preserves Feb 29
        val leapNext = CalendarOccurrenceHelper.nextOccurrenceDate(anniversary, LocalDate.of(2027, 3, 1), ZoneId.of("UTC"))
        assertEquals(LocalDate.of(2028, 2, 29), leapNext)
    }

    @Test
    fun `non-recurring past event returns null next occurrence`() {
        val pastEvent = CalendarEvent(
            id = "e2",
            coupleId = "c1",
            creatorId = "u1",
            updatedBy = null,
            title = "Dinner",
            description = null,
            allDay = true,
            localDate = "2025-11-01",
            startAtIso = null,
            endAtIso = null,
            recurrenceRule = RecurrenceRule.NONE,
            reminderMinutesBefore = null,
            nextOccurrenceDate = null,
            nextOccurrenceAtIso = null,
            version = 1L,
            createdAtIso = "2025-10-01T00:00:00Z",
            updatedAtIso = "2025-10-01T00:00:00Z",
        )
        assertNull(CalendarOccurrenceHelper.nextOccurrenceDate(pastEvent, LocalDate.of(2026, 12, 8), ZoneId.of("UTC")))
        assertNull(CalendarOccurrenceHelper.daysUntilNext(pastEvent, LocalDate.of(2026, 12, 8), ZoneId.of("UTC")))
    }
}
