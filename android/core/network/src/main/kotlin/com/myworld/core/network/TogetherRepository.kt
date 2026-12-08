package com.myworld.core.network

import com.myworld.core.database.dao.HomeCacheDao
import com.myworld.core.database.entity.CachedCalendarEventEntity
import com.myworld.core.database.entity.CachedVirtualDateEntity
import com.myworld.core.model.ActivityDeck
import com.myworld.core.model.CalendarEvent
import com.myworld.core.model.ChecklistItem
import com.myworld.core.model.RecurrenceRule
import com.myworld.core.model.VirtualDate
import com.myworld.core.model.VirtualDateActivityType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decouples local WorkManager reminder scheduling (in :core:notifications) from :core:network.
 */
interface CalendarReminderPort {
    suspend fun syncReminders(events: List<CalendarEvent>, virtualDates: List<VirtualDate>)
    fun cancelAll()
}

@Singleton
class TogetherRepository @Inject constructor(
    private val api: MyWorldApiClient,
    private val homeCacheDao: HomeCacheDao,
    private val json: Json,
    private val reminderPort: CalendarReminderPort,
) {
    fun observeCalendarEvents(coupleId: String): Flow<List<CalendarEvent>> {
        return homeCacheDao.observeCalendarEvents(coupleId).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<CalendarEventDto>(row.payloadJson).toDomain() }.getOrNull()
            }
        }
    }

    fun observeVirtualDates(coupleId: String): Flow<List<VirtualDate>> {
        return homeCacheDao.observeVirtualDates(coupleId).map { rows ->
            rows.mapNotNull { row ->
                runCatching { json.decodeFromString<VirtualDateDto>(row.payloadJson).toDomain() }.getOrNull()
            }
        }
    }

    suspend fun refreshAll(coupleId: String) {
        val zoneId = ZoneId.systemDefault().id
        val eventsDto = api.listCalendarEvents(coupleId, zoneId)
        val datesDto = api.listVirtualDates(coupleId)
        val nowMs = System.currentTimeMillis()
        homeCacheDao.replaceCalendarEvents(
            coupleId = coupleId,
            events = eventsDto.map { dto ->
                CachedCalendarEventEntity(
                    id = dto.id,
                    coupleId = coupleId,
                    payloadJson = json.encodeToString(dto),
                    updatedAtEpochMs = nowMs,
                )
            },
        )
        homeCacheDao.replaceVirtualDates(
            coupleId = coupleId,
            dates = datesDto.map { dto ->
                val schedMs = runCatching { Instant.parse(dto.scheduledAt).toEpochMilli() }.getOrDefault(nowMs)
                CachedVirtualDateEntity(
                    id = dto.id,
                    coupleId = coupleId,
                    payloadJson = json.encodeToString(dto),
                    scheduledAtEpochMs = schedMs,
                )
            },
        )
        reminderPort.syncReminders(
            events = eventsDto.map { it.toDomain() },
            virtualDates = datesDto.map { it.toDomain() },
        )
    }

    suspend fun createCalendarEvent(
        coupleId: String,
        title: String,
        description: String?,
        allDay: Boolean,
        localDate: String?,
        startAtIso: String?,
        endAtIso: String?,
        recurrenceRule: RecurrenceRule,
        reminderMinutesBefore: Int?,
    ): CalendarEvent {
        val created = api.createCalendarEvent(
            coupleId = coupleId,
            request = CreateCalendarEventRequestDto(
                title = title,
                description = description,
                allDay = allDay,
                localDate = if (allDay) localDate else null,
                startAt = if (allDay) null else startAtIso,
                endAt = if (allDay) null else endAtIso,
                recurrenceRule = recurrenceRule.name,
                reminderMinutesBefore = reminderMinutesBefore,
                timezone = ZoneId.systemDefault().id,
            ),
        )
        refreshAll(coupleId)
        return created.toDomain()
    }

    suspend fun updateCalendarEvent(
        coupleId: String,
        eventId: String,
        expectedVersion: Long,
        title: String?,
        description: String?,
        allDay: Boolean?,
        localDate: String?,
        startAtIso: String?,
        endAtIso: String?,
        recurrenceRule: RecurrenceRule?,
        reminderMinutesBefore: Int?,
        clearReminder: Boolean = false,
    ): CalendarEvent {
        val updated = api.updateCalendarEvent(
            coupleId = coupleId,
            eventId = eventId,
            request = UpdateCalendarEventRequestDto(
                expectedVersion = expectedVersion,
                title = title,
                description = description,
                allDay = allDay,
                localDate = localDate,
                startAt = startAtIso,
                endAt = endAtIso,
                recurrenceRule = recurrenceRule?.name,
                reminderMinutesBefore = reminderMinutesBefore,
                clearReminder = clearReminder,
                timezone = ZoneId.systemDefault().id,
            ),
        )
        refreshAll(coupleId)
        return updated.toDomain()
    }

    suspend fun deleteCalendarEvent(coupleId: String, eventId: String) {
        api.deleteCalendarEvent(coupleId, eventId)
        refreshAll(coupleId)
    }

    suspend fun createVirtualDate(
        coupleId: String,
        title: String,
        scheduledAtIso: String,
        activityType: VirtualDateActivityType,
        description: String?,
        checklistItems: List<ChecklistItem>?,
    ): VirtualDate {
        val created = api.createVirtualDate(
            coupleId = coupleId,
            request = CreateVirtualDateRequestDto(
                title = title,
                scheduledAt = scheduledAtIso,
                activityType = activityType.name,
                description = description,
                checklistItems = checklistItems?.map { ChecklistItemDto(it.id, it.label, it.checked) },
            ),
        )
        refreshAll(coupleId)
        return created.toDomain()
    }

    suspend fun updateVirtualDateChecklist(
        coupleId: String,
        date: VirtualDate,
        checklistItems: List<ChecklistItem>,
    ): VirtualDate {
        val updated = api.updateVirtualDate(
            coupleId = coupleId,
            dateId = date.id,
            request = UpdateVirtualDateRequestDto(
                expectedVersion = date.version,
                checklistItems = checklistItems.map { ChecklistItemDto(it.id, it.label, it.checked) },
            ),
        )
        refreshAll(coupleId)
        return updated.toDomain()
    }

    suspend fun startVirtualDate(coupleId: String, dateId: String): VirtualDate {
        val updated = api.startVirtualDate(coupleId, dateId)
        refreshAll(coupleId)
        return updated.toDomain()
    }

    suspend fun completeVirtualDate(coupleId: String, dateId: String): VirtualDate {
        val updated = api.completeVirtualDate(coupleId, dateId)
        refreshAll(coupleId)
        return updated.toDomain()
    }

    suspend fun cancelVirtualDate(coupleId: String, dateId: String): VirtualDate {
        val updated = api.cancelVirtualDate(coupleId, dateId)
        refreshAll(coupleId)
        return updated.toDomain()
    }

    suspend fun deleteVirtualDate(coupleId: String, dateId: String) {
        api.deleteVirtualDate(coupleId, dateId)
        refreshAll(coupleId)
    }

    suspend fun loadActivityBank(): List<ActivityDeck> =
        api.getVirtualDateActivityBank().map { it.toDomain() }
}
