package com.myworld.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class RecurrenceRule(val displayLabel: String) {
    NONE("One-time"),
    ANNUAL("Yearly"),
    MONTHLY("Monthly"),
}

enum class VirtualDateActivityType(val displayName: String) {
    CONVERSATION_PROMPTS("Deep Prompts"),
    QUESTION_GAME("Question Game"),
    SHARED_QUIZ("Shared Quiz"),
    DRAWING_TOGETHER("Sketch Together"),
    DATE_CHECKLIST("Date Checklist"),
    PLANNED_CALL("Voice / Video Date"),
}

enum class VirtualDateStatus {
    PLANNED,
    ACTIVE,
    COMPLETED,
    CANCELLED,
}

data class CalendarEvent(
    val id: String,
    val coupleId: String,
    val creatorId: String,
    val updatedBy: String?,
    val title: String,
    val description: String?,
    val allDay: Boolean,
    val localDate: String?,
    val startAtIso: String?,
    val endAtIso: String?,
    val recurrenceRule: RecurrenceRule,
    val reminderMinutesBefore: Int?,
    val nextOccurrenceDate: String?,
    val nextOccurrenceAtIso: String?,
    val version: Long,
    val createdAtIso: String,
    val updatedAtIso: String,
)

data class ChecklistItem(
    val id: String,
    val label: String,
    val checked: Boolean = false,
)

data class VirtualDate(
    val id: String,
    val coupleId: String,
    val creatorId: String,
    val updatedBy: String?,
    val title: String,
    val scheduledAtIso: String,
    val activityType: VirtualDateActivityType,
    val description: String?,
    val status: VirtualDateStatus,
    val checklistItems: List<ChecklistItem>,
    val completedAtIso: String?,
    val version: Long,
    val createdAtIso: String,
    val updatedAtIso: String,
)

data class ActivityPrompt(
    val id: String,
    val prompt: String,
    val followUp: String? = null,
    val options: List<String> = emptyList(),
)

data class ActivityDeck(
    val activityType: VirtualDateActivityType,
    val title: String,
    val subtitle: String,
    val items: List<ActivityPrompt>,
)

object CalendarOccurrenceHelper {

    fun nextOccurrenceDate(
        event: CalendarEvent,
        today: LocalDate,
        viewerZone: ZoneId,
    ): LocalDate? {
        if (event.allDay) {
            val anchor = event.localDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
            return nextDateForRule(anchor, event.recurrenceRule, today)
        }
        event.nextOccurrenceAtIso?.let { iso ->
            val inst = runCatching { Instant.parse(iso) }.getOrNull()
            if (inst != null) return inst.atZone(viewerZone).toLocalDate()
        }
        val start = event.startAtIso?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        val anchorDate = start.atZone(viewerZone).toLocalDate()
        return nextDateForRule(anchorDate, event.recurrenceRule, today)
    }

    fun daysUntilNext(
        event: CalendarEvent,
        today: LocalDate,
        viewerZone: ZoneId,
    ): Long? {
        val next = nextOccurrenceDate(event, today, viewerZone) ?: return null
        return ChronoUnit.DAYS.between(today, next)
    }

    fun nextDateForRule(
        anchor: LocalDate,
        rule: RecurrenceRule,
        today: LocalDate,
    ): LocalDate? {
        return when (rule) {
            RecurrenceRule.NONE -> if (!anchor.isBefore(today)) anchor else null
            RecurrenceRule.ANNUAL -> {
                var year = maxOf(anchor.year, today.year)
                var candidate = dateForYear(anchor, year)
                while (candidate.isBefore(today)) {
                    year += 1
                    candidate = dateForYear(anchor, year)
                }
                candidate
            }
            RecurrenceRule.MONTHLY -> {
                var ym = maxOf(YearMonth.from(anchor), YearMonth.from(today))
                var candidate = dateForMonth(anchor.dayOfMonth, ym)
                while (candidate.isBefore(today)) {
                    ym = ym.plusMonths(1)
                    candidate = dateForMonth(anchor.dayOfMonth, ym)
                }
                candidate
            }
        }
    }

    private fun dateForYear(anchor: LocalDate, year: Int): LocalDate {
        val ym = YearMonth.of(year, anchor.month)
        return ym.atDay(minOf(anchor.dayOfMonth, ym.lengthOfMonth()))
    }

    private fun dateForMonth(dayOfMonth: Int, ym: YearMonth): LocalDate =
        ym.atDay(minOf(dayOfMonth, ym.lengthOfMonth()))
}
