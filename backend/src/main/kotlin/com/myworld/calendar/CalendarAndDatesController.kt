package com.myworld.calendar

import com.myworld.shared.AuthenticatedUser
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

data class CreateCalendarEventRequest(
    @field:NotBlank
    @field:Size(max = 120)
    val title: String,
    @field:Size(max = 2000)
    val description: String? = null,
    val allDay: Boolean = false,
    val localDate: LocalDate? = null,
    val startAt: Instant? = null,
    val endAt: Instant? = null,
    val recurrenceRule: String? = "NONE",
    val reminderMinutesBefore: Int? = null,
    val timezone: String? = null,
)

data class UpdateCalendarEventRequest(
    @field:NotNull
    val expectedVersion: Long,
    @field:Size(max = 120)
    val title: String? = null,
    @field:Size(max = 2000)
    val description: String? = null,
    val allDay: Boolean? = null,
    val localDate: LocalDate? = null,
    val startAt: Instant? = null,
    val endAt: Instant? = null,
    val recurrenceRule: String? = null,
    val reminderMinutesBefore: Int? = null,
    val clearReminder: Boolean = false,
    val timezone: String? = null,
)

data class CreateVirtualDateRequest(
    @field:NotBlank
    @field:Size(max = 120)
    val title: String,
    @field:NotNull
    val scheduledAt: Instant,
    @field:NotBlank
    val activityType: String,
    @field:Size(max = 2000)
    val description: String? = null,
    val checklistItems: List<ChecklistItemDto>? = null,
)

data class UpdateVirtualDateRequest(
    @field:NotNull
    val expectedVersion: Long,
    @field:Size(max = 120)
    val title: String? = null,
    val scheduledAt: Instant? = null,
    val activityType: String? = null,
    @field:Size(max = 2000)
    val description: String? = null,
    val checklistItems: List<ChecklistItemDto>? = null,
)

@RestController
class CalendarAndDatesController(
    private val calendarService: CalendarService,
    private val virtualDateService: VirtualDateService,
) {

    @GetMapping("/api/v1/couples/{coupleId}/calendar-events")
    fun listCalendarEvents(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @RequestParam(required = false) timezone: String?,
    ): List<CalendarEventDto> = calendarService.listEvents(principal.userId, coupleId, timezone)

    @PostMapping("/api/v1/couples/{coupleId}/calendar-events")
    fun createCalendarEvent(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: CreateCalendarEventRequest,
    ): CalendarEventDto = calendarService.createEvent(
        userId = principal.userId,
        coupleId = coupleId,
        titleRaw = request.title,
        descriptionRaw = request.description,
        allDay = request.allDay,
        localDate = request.localDate,
        startAt = request.startAt,
        endAt = request.endAt,
        recurrenceRuleRaw = request.recurrenceRule,
        reminderMinutesBefore = request.reminderMinutesBefore,
        timezoneRaw = request.timezone,
    )

    @PatchMapping("/api/v1/couples/{coupleId}/calendar-events/{eventId}")
    fun updateCalendarEvent(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable eventId: UUID,
        @Valid @RequestBody request: UpdateCalendarEventRequest,
    ): CalendarEventDto = calendarService.updateEvent(
        userId = principal.userId,
        coupleId = coupleId,
        eventId = eventId,
        expectedVersion = request.expectedVersion,
        titleRaw = request.title,
        descriptionRaw = request.description,
        allDay = request.allDay,
        localDate = request.localDate,
        startAt = request.startAt,
        endAt = request.endAt,
        recurrenceRuleRaw = request.recurrenceRule,
        reminderMinutesBefore = request.reminderMinutesBefore,
        clearReminder = request.clearReminder,
        timezoneRaw = request.timezone,
    )

    @DeleteMapping("/api/v1/couples/{coupleId}/calendar-events/{eventId}")
    fun deleteCalendarEvent(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable eventId: UUID,
    ): ResponseEntity<Void> {
        calendarService.deleteEvent(principal.userId, coupleId, eventId)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/api/v1/couples/{coupleId}/virtual-dates")
    fun listVirtualDates(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): List<VirtualDateDto> = virtualDateService.listDates(principal.userId, coupleId)

    @PostMapping("/api/v1/couples/{coupleId}/virtual-dates")
    fun createVirtualDate(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: CreateVirtualDateRequest,
    ): VirtualDateDto = virtualDateService.createDate(
        userId = principal.userId,
        coupleId = coupleId,
        titleRaw = request.title,
        scheduledAt = request.scheduledAt,
        activityTypeRaw = request.activityType,
        descriptionRaw = request.description,
        checklistItems = request.checklistItems,
    )

    @PatchMapping("/api/v1/couples/{coupleId}/virtual-dates/{dateId}")
    fun updateVirtualDate(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable dateId: UUID,
        @Valid @RequestBody request: UpdateVirtualDateRequest,
    ): VirtualDateDto = virtualDateService.updateDate(
        userId = principal.userId,
        coupleId = coupleId,
        dateId = dateId,
        expectedVersion = request.expectedVersion,
        titleRaw = request.title,
        scheduledAt = request.scheduledAt,
        activityTypeRaw = request.activityType,
        descriptionRaw = request.description,
        checklistItems = request.checklistItems,
    )

    @PostMapping("/api/v1/couples/{coupleId}/virtual-dates/{dateId}/start")
    fun startVirtualDate(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable dateId: UUID,
    ): VirtualDateDto = virtualDateService.transitionStatus(
        userId = principal.userId,
        coupleId = coupleId,
        dateId = dateId,
        targetStatus = VirtualDateStatus.ACTIVE,
    )

    @PostMapping("/api/v1/couples/{coupleId}/virtual-dates/{dateId}/complete")
    fun completeVirtualDate(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable dateId: UUID,
    ): VirtualDateDto = virtualDateService.transitionStatus(
        userId = principal.userId,
        coupleId = coupleId,
        dateId = dateId,
        targetStatus = VirtualDateStatus.COMPLETED,
    )

    @PostMapping("/api/v1/couples/{coupleId}/virtual-dates/{dateId}/cancel")
    fun cancelVirtualDate(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable dateId: UUID,
    ): VirtualDateDto = virtualDateService.transitionStatus(
        userId = principal.userId,
        coupleId = coupleId,
        dateId = dateId,
        targetStatus = VirtualDateStatus.CANCELLED,
    )

    @DeleteMapping("/api/v1/couples/{coupleId}/virtual-dates/{dateId}")
    fun deleteVirtualDate(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable dateId: UUID,
    ): ResponseEntity<Void> {
        virtualDateService.deleteDate(principal.userId, coupleId, dateId)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/api/v1/virtual-dates/activity-bank")
    fun getActivityBank(): List<ActivityDeckDto> = virtualDateService.getActivityBank()
}
