package com.myworld.feature.home

import androidx.compose.runtime.Immutable
import com.myworld.core.model.LoveClockDateMode
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.ZonedDateTime

@Immutable
data class LoveClockElapsed(
    val years: Int,
    val days: Int,
    val hours: Long,
    val minutes: Long,
    val seconds: Long,
)

/**
 * Computes elapsed relationship duration from a canonical UTC instant without network polling.
 * Uses calendar-aware Period for years + days and exact Duration for hours/minutes/seconds.
 */
object LoveClockCalculator {

    fun calculate(
        startUtc: Instant,
        nowUtc: Instant,
        displayZone: ZoneId,
        mode: LoveClockDateMode = LoveClockDateMode.EXACT_INSTANT,
    ): LoveClockElapsed {
        val effectiveStart: ZonedDateTime = when (mode) {
            LoveClockDateMode.EXACT_INSTANT -> startUtc.atZone(displayZone)
            LoveClockDateMode.DATE_ONLY -> {
                val localDate: LocalDate = startUtc.atZone(displayZone).toLocalDate()
                localDate.atStartOfDay(displayZone)
            }
        }
        val effectiveNow = nowUtc.atZone(displayZone)
        if (!effectiveNow.isAfter(effectiveStart)) {
            return LoveClockElapsed(years = 0, days = 0, hours = 0, minutes = 0, seconds = 0)
        }

        var years = Period.between(effectiveStart.toLocalDate(), effectiveNow.toLocalDate()).years
        var afterYears = effectiveStart.plusYears(years.toLong())
        if (afterYears.isAfter(effectiveNow)) {
            years = maxOf(0, years - 1)
            afterYears = effectiveStart.plusYears(years.toLong())
        }

        val remaining = Duration.between(afterYears, effectiveNow)
        val totalDays = remaining.toDays().toInt()
        val afterDays = remaining.minusDays(totalDays.toLong())
        val hours = afterDays.toHours()
        val minutes = afterDays.minusHours(hours).toMinutes()
        val seconds = afterDays.minusHours(hours).minusMinutes(minutes).seconds

        return LoveClockElapsed(
            years = years,
            days = totalDays,
            hours = hours,
            minutes = minutes,
            seconds = seconds,
        )
    }
}
