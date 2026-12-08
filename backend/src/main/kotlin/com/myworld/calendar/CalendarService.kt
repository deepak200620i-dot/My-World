package com.myworld.calendar

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.identity.UserRepository
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.NotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.UUID

@Service
class CalendarService(
    private val calendarEventRepository: CalendarEventRepository,
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val userRepository: UserRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val realtimeEventPublisher: RealtimeEventPublisher,
    private val notificationService: NotificationService,
    private val clock: Clock,
) {

    @Transactional(readOnly = true)
    fun listEvents(
        userId: UUID,
        coupleId: UUID,
        timezoneRaw: String? = null,
    ): List<CalendarEventDto> {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val zone = parseZoneOrUtc(timezoneRaw)
        val today = LocalDate.now(clock.withZone(zone))
        val now = clock.instant()
        return calendarEventRepository.findAllByCoupleIdOrderByCreatedAtDesc(coupleId)
            .map { it.toDto(today, now, zone) }
            .sortedWith(
                compareBy<CalendarEventDto>(
                    { it.nextOccurrenceDate == null },
                    { it.nextOccurrenceDate ?: LocalDate.MAX },
                    { it.nextOccurrenceAt ?: Instant.MAX },
                    { it.createdAt },
                ),
            )
    }

    @Transactional
    fun createEvent(
        userId: UUID,
        coupleId: UUID,
        titleRaw: String,
        descriptionRaw: String?,
        allDay: Boolean,
        localDate: LocalDate?,
        startAt: Instant?,
        endAt: Instant?,
        recurrenceRuleRaw: String?,
        reminderMinutesBefore: Int?,
        timezoneRaw: String? = null,
    ): CalendarEventDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val title = normalizeTitle(titleRaw)
        val description = normalizeDescription(descriptionRaw)
        val recurrence = parseRecurrence(recurrenceRuleRaw)
        validateReminder(reminderMinutesBefore)
        val schedule = validateSchedule(allDay, localDate, startAt, endAt)

        val now = clock.instant()
        val entity = calendarEventRepository.save(
            CalendarEventEntity(
                id = UUID.randomUUID(),
                coupleId = coupleId,
                creatorId = userId,
                updatedBy = userId,
                title = title,
                description = description,
                allDay = allDay,
                localDate = schedule.localDate,
                startAt = schedule.startAt,
                endAt = schedule.endAt,
                recurrenceRule = recurrence.name,
                reminderMinutesBefore = reminderMinutesBefore,
                version = 1L,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val zone = parseZoneOrUtc(timezoneRaw)
        val dto = entity.toDto(LocalDate.now(clock.withZone(zone)), now, zone)
        publishCalendarEvent(coupleId, "CREATED", dto)
        notifyPartner(userId, coupleId, "calendar event", dto.title, dto.id)
        return dto
    }

    @Transactional
    fun updateEvent(
        userId: UUID,
        coupleId: UUID,
        eventId: UUID,
        expectedVersion: Long,
        titleRaw: String?,
        descriptionRaw: String?,
        allDay: Boolean?,
        localDate: LocalDate?,
        startAt: Instant?,
        endAt: Instant?,
        recurrenceRuleRaw: String?,
        reminderMinutesBefore: Int?,
        clearReminder: Boolean = false,
        timezoneRaw: String? = null,
    ): CalendarEventDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val entity = calendarEventRepository.findByIdAndCoupleId(eventId, coupleId)
            ?: throw NotFoundException("CALENDAR_EVENT_NOT_FOUND", "Calendar event not found")
        if (entity.version != expectedVersion) {
            throw ConflictException(
                "VERSION_CONFLICT",
                "Calendar event was updated elsewhere (current version: ${entity.version})",
            )
        }

        val targetAllDay = allDay ?: entity.allDay
        val schedule = validateSchedule(
            allDay = targetAllDay,
            localDate = if (allDay == null || targetAllDay) localDate ?: entity.localDate else null,
            startAt = if (allDay == null || !targetAllDay) startAt ?: entity.startAt else null,
            endAt = if (allDay == null || !targetAllDay) endAt ?: entity.endAt else null,
        )

        titleRaw?.let { entity.title = normalizeTitle(it) }
        if (descriptionRaw != null) {
            entity.description = normalizeDescription(descriptionRaw)
        }
        recurrenceRuleRaw?.let { entity.recurrenceRule = parseRecurrence(it).name }
        if (clearReminder) {
            entity.reminderMinutesBefore = null
        } else if (reminderMinutesBefore != null) {
            validateReminder(reminderMinutesBefore)
            entity.reminderMinutesBefore = reminderMinutesBefore
        }

        entity.allDay = targetAllDay
        entity.localDate = schedule.localDate
        entity.startAt = schedule.startAt
        entity.endAt = schedule.endAt
        entity.updatedBy = userId
        entity.version += 1L
        entity.updatedAt = clock.instant()

        val saved = calendarEventRepository.save(entity)
        val zone = parseZoneOrUtc(timezoneRaw)
        val dto = saved.toDto(LocalDate.now(clock.withZone(zone)), saved.updatedAt, zone)
        publishCalendarEvent(coupleId, "UPDATED", dto)
        return dto
    }

    @Transactional
    fun deleteEvent(userId: UUID, coupleId: UUID, eventId: UUID) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        requireActiveCouple(coupleId)

        val entity = calendarEventRepository.findByIdAndCoupleId(eventId, coupleId)
            ?: throw NotFoundException("CALENDAR_EVENT_NOT_FOUND", "Calendar event not found")
        calendarEventRepository.delete(entity)
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALENDAR_CHANGED",
            payload = mapOf(
                "action" to "DELETED",
                "eventId" to eventId,
                "actorUserId" to userId,
            ),
        )
    }

    private fun requireActiveCouple(coupleId: UUID) {
        val space = coupleSpaceRepository.findById(coupleId).orElse(null)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status != "ACTIVE") {
            throw ConflictException("COUPLE_NOT_ACTIVE", "Calendar changes require an active linked couple space")
        }
    }

    private fun publishCalendarEvent(coupleId: UUID, action: String, dto: CalendarEventDto) {
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "CALENDAR_CHANGED",
            payload = mapOf(
                "action" to action,
                "event" to dto,
            ),
        )
    }

    private fun notifyPartner(
        actorUserId: UUID,
        coupleId: UUID,
        kind: String,
        title: String,
        entityId: UUID,
    ) {
        val partner = coupleMemberRepository
            .findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
            .firstOrNull { it.id.userId != actorUserId }
            ?: return
        val actorName = userRepository.findById(actorUserId).orElse(null)?.displayName ?: "Your partner"
        notificationService.notifyCalendarUpdate(
            recipientUserId = partner.id.userId,
            coupleId = coupleId,
            actorDisplayName = actorName,
            kind = kind,
            title = title,
            entityId = entityId,
        )
    }

    private data class ValidatedSchedule(
        val localDate: LocalDate?,
        val startAt: Instant?,
        val endAt: Instant?,
    )

    private fun validateSchedule(
        allDay: Boolean,
        localDate: LocalDate?,
        startAt: Instant?,
        endAt: Instant?,
    ): ValidatedSchedule {
        return if (allDay) {
            val resolvedDate = localDate
                ?: throw BadRequestException("LOCAL_DATE_REQUIRED", "All-day events must specify localDate (YYYY-MM-DD)")
            ValidatedSchedule(localDate = resolvedDate, startAt = null, endAt = null)
        } else {
            val resolvedStart = startAt
                ?: throw BadRequestException("START_AT_REQUIRED", "Timed events must specify startAt")
            if (endAt != null && endAt.isBefore(resolvedStart)) {
                throw BadRequestException("INVALID_TIME_RANGE", "endAt cannot be before startAt")
            }
            ValidatedSchedule(localDate = null, startAt = resolvedStart, endAt = endAt)
        }
    }

    private fun normalizeTitle(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 120) {
            throw BadRequestException("INVALID_TITLE", "Title must be between 1 and 120 characters")
        }
        return trimmed
    }

    private fun normalizeDescription(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed.length > 2000) {
            throw BadRequestException("INVALID_DESCRIPTION", "Description cannot exceed 2000 characters")
        }
        return trimmed
    }

    private fun parseRecurrence(raw: String?): RecurrenceRule {
        val normalized = raw?.trim()?.takeIf { it.isNotEmpty() }?.uppercase() ?: return RecurrenceRule.NONE
        return try {
            RecurrenceRule.valueOf(normalized)
        } catch (_: Exception) {
            throw BadRequestException("INVALID_RECURRENCE", "Unsupported recurrence rule: $raw")
        }
    }

    private fun validateReminder(minutes: Int?) {
        if (minutes != null && (minutes < 0 || minutes > 43_200)) {
            throw BadRequestException("INVALID_REMINDER", "Reminder must be between 0 and 43200 minutes before event")
        }
    }

    private fun parseZoneOrUtc(timezoneRaw: String?): ZoneId {
        val candidate = timezoneRaw?.trim()?.takeIf { it.isNotEmpty() } ?: return ZoneOffset.UTC
        return try {
            ZoneId.of(candidate)
        } catch (_: Exception) {
            ZoneOffset.UTC
        }
    }

    private fun CalendarEventEntity.toDto(
        todayInZone: LocalDate,
        now: Instant,
        viewerZone: ZoneId,
    ): CalendarEventDto {
        val rule = runCatching { RecurrenceRule.valueOf((recurrenceRule ?: "NONE").uppercase()) }
            .getOrDefault(RecurrenceRule.NONE)

        val (nextDate, nextAt) = if (allDay) {
            val baseDate = localDate
            val next = if (baseDate == null) null else computeNextOccurrenceDate(baseDate, rule, todayInZone)
            next to null
        } else {
            val baseStart = startAt
            if (baseStart == null) {
                null to null
            } else {
                val nextInstant = computeNextOccurrenceInstant(baseStart, rule, now, viewerZone)
                val nextDateInZone = nextInstant?.atZone(viewerZone)?.toLocalDate()
                nextDateInZone to nextInstant
            }
        }

        return CalendarEventDto(
            id = id,
            coupleId = coupleId,
            creatorId = creatorId,
            updatedBy = updatedBy,
            title = title,
            description = description,
            allDay = allDay,
            localDate = localDate,
            startAt = startAt,
            endAt = endAt,
            recurrenceRule = rule.name,
            reminderMinutesBefore = reminderMinutesBefore,
            nextOccurrenceDate = nextDate,
            nextOccurrenceAt = nextAt,
            version = version,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    companion object {
        /**
         * Computes the next date >= [referenceDate] for an all-day event without timezone shifting.
         * Preserves original day-of-month across leap years (e.g. Feb 29 -> Feb 28 on non-leap years, Feb 29 on leap years).
         */
        fun computeNextOccurrenceDate(
            anchorDate: LocalDate,
            rule: RecurrenceRule,
            referenceDate: LocalDate,
        ): LocalDate? {
            return when (rule) {
                RecurrenceRule.NONE -> if (!anchorDate.isBefore(referenceDate)) anchorDate else null
                RecurrenceRule.ANNUAL -> {
                    var year = maxOf(anchorDate.year, referenceDate.year)
                    var candidate = dateForYearPreservingDay(anchorDate, year)
                    while (candidate.isBefore(referenceDate)) {
                        year += 1
                        candidate = dateForYearPreservingDay(anchorDate, year)
                    }
                    candidate
                }
                RecurrenceRule.MONTHLY -> {
                    var ym = maxOf(YearMonth.from(anchorDate), YearMonth.from(referenceDate))
                    var candidate = dateForMonthPreservingDay(anchorDate.dayOfMonth, ym)
                    while (candidate.isBefore(referenceDate)) {
                        ym = ym.plusMonths(1)
                        candidate = dateForMonthPreservingDay(anchorDate.dayOfMonth, ym)
                    }
                    candidate
                }
            }
        }

        fun computeNextOccurrenceInstant(
            anchorStart: Instant,
            rule: RecurrenceRule,
            now: Instant,
            zone: ZoneId,
        ): Instant? {
            return when (rule) {
                RecurrenceRule.NONE -> if (!anchorStart.isBefore(now)) anchorStart else null
                RecurrenceRule.ANNUAL -> {
                    val zoned = anchorStart.atZone(zone)
                    val nowZoned = now.atZone(zone)
                    var year = maxOf(zoned.year, nowZoned.year)
                    var candidate = zonedDateForYear(zoned, year)
                    while (candidate.toInstant().isBefore(now)) {
                        year += 1
                        candidate = zonedDateForYear(zoned, year)
                    }
                    candidate.toInstant()
                }
                RecurrenceRule.MONTHLY -> {
                    val zoned = anchorStart.atZone(zone)
                    val nowZoned = now.atZone(zone)
                    var ym = maxOf(YearMonth.from(zoned), YearMonth.from(nowZoned))
                    var candidate = zonedDateForMonth(zoned, ym)
                    while (candidate.toInstant().isBefore(now)) {
                        ym = ym.plusMonths(1)
                        candidate = zonedDateForMonth(zoned, ym)
                    }
                    candidate.toInstant()
                }
            }
        }

        private fun dateForYearPreservingDay(anchor: LocalDate, year: Int): LocalDate {
            val ym = YearMonth.of(year, anchor.month)
            return ym.atDay(minOf(anchor.dayOfMonth, ym.lengthOfMonth()))
        }

        private fun dateForMonthPreservingDay(dayOfMonth: Int, ym: YearMonth): LocalDate =
            ym.atDay(minOf(dayOfMonth, ym.lengthOfMonth()))

        private fun zonedDateForYear(zoned: ZonedDateTime, year: Int): ZonedDateTime {
            val date = dateForYearPreservingDay(zoned.toLocalDate(), year)
            return ZonedDateTime.of(date, zoned.toLocalTime(), zoned.zone)
        }

        private fun zonedDateForMonth(zoned: ZonedDateTime, ym: YearMonth): ZonedDateTime {
            val date = dateForMonthPreservingDay(zoned.dayOfMonth, ym)
            return ZonedDateTime.of(date, zoned.toLocalTime(), zoned.zone)
        }
    }
}
