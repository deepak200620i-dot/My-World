package com.myworld.calendar

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberEntity
import com.myworld.couple.CoupleMemberId
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceEntity
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.identity.UserEntity
import com.myworld.identity.UserRepository
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.ForbiddenException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class CalendarServiceTest {

    private val fixedNow = Instant.parse("2026-12-08T14:30:00Z")
    private val clock = Clock.fixed(fixedNow, ZoneOffset.UTC)

    @Test
    fun `all-day events store localDate with null startAt and do not shift day across timezones`() {
        val eventRepo = mock<CalendarEventRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val coupleId = UUID.randomUUID()
        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")
        val memberB = CoupleMemberEntity(CoupleMemberId(coupleId, userB), "PARTNER")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE")).thenReturn(memberA)
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userB, "ACTIVE")).thenReturn(memberB)
        whenever(spaceRepo.findById(coupleId)).thenReturn(Optional.of(CoupleSpaceEntity(id = coupleId, status = "ACTIVE")))
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")).thenReturn(listOf(memberA, memberB))
        whenever(userRepo.findById(userA)).thenReturn(Optional.of(UserEntity(userA, "subA", "a@t.com", "Alice")))

        val savedEvents = mutableListOf<CalendarEventEntity>()
        whenever(eventRepo.save(any<CalendarEventEntity>())).thenAnswer {
            val entity = it.arguments[0] as CalendarEventEntity
            savedEvents.add(entity)
            entity
        }
        whenever(eventRepo.findAllByCoupleIdOrderByCreatedAtDesc(coupleId)).thenReturn(savedEvents)

        val service = CalendarService(eventRepo, spaceRepo, memberRepo, userRepo, authz, wsPublisher, notifService, clock)

        val anniversary = LocalDate.of(2024, 5, 14)
        val created = service.createEvent(
            userId = userA,
            coupleId = coupleId,
            titleRaw = "Our Anniversary",
            descriptionRaw = "First day together",
            allDay = true,
            localDate = anniversary,
            startAt = null,
            endAt = null,
            recurrenceRuleRaw = "ANNUAL",
            reminderMinutesBefore = 1440,
            timezoneRaw = "America/Los_Angeles",
        )

        assertEquals(true, created.allDay)
        assertEquals(anniversary, created.localDate)
        assertNull(created.startAt)
        assertEquals(LocalDate.of(2027, 5, 14), created.nextOccurrenceDate)

        // Partner in UTC+14 / Tokyo must still see exact localDate and nextOccurrenceDate on May 14
        val listedInTokyo = service.listEvents(userB, coupleId, "Asia/Tokyo").single()
        val listedInLa = service.listEvents(userA, coupleId, "America/Los_Angeles").single()
        assertEquals(LocalDate.of(2024, 5, 14), listedInTokyo.localDate)
        assertEquals(LocalDate.of(2027, 5, 14), listedInTokyo.nextOccurrenceDate)
        assertEquals(LocalDate.of(2027, 5, 14), listedInLa.nextOccurrenceDate)

        verify(wsPublisher).publishToCouple(eq(coupleId), eq("CALENDAR_CHANGED"), any())
        verify(notifService).notifyCalendarUpdate(eq(userB), eq(coupleId), eq("Alice"), eq("calendar event"), eq("Our Anniversary"), eq(created.id))
    }

    @Test
    fun `computeNextOccurrenceDate handles leap year Feb 29 safely across leap and non-leap years`() {
        val anchor = LocalDate.of(2024, 2, 29)
        assertEquals(LocalDate.of(2027, 2, 28), CalendarService.computeNextOccurrenceDate(anchor, RecurrenceRule.ANNUAL, LocalDate.of(2026, 12, 8)))
        assertEquals(LocalDate.of(2028, 2, 29), CalendarService.computeNextOccurrenceDate(anchor, RecurrenceRule.ANNUAL, LocalDate.of(2027, 3, 1)))
        assertEquals(LocalDate.of(2024, 2, 29), CalendarService.computeNextOccurrenceDate(anchor, RecurrenceRule.ANNUAL, LocalDate.of(2024, 2, 29)))
    }

    @Test
    fun `updateEvent enforces expectedVersion conflict and rejects invalid all-day input`() {
        val eventRepo = mock<CalendarEventRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val coupleId = UUID.randomUUID()
        val userA = UUID.randomUUID()
        val eventId = UUID.randomUUID()
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE")).thenReturn(memberA)
        whenever(spaceRepo.findById(coupleId)).thenReturn(Optional.of(CoupleSpaceEntity(id = coupleId, status = "ACTIVE")))
        whenever(eventRepo.findByIdAndCoupleId(eventId, coupleId)).thenReturn(
            CalendarEventEntity(
                id = eventId,
                coupleId = coupleId,
                creatorId = userA,
                title = "Birthday",
                allDay = true,
                localDate = LocalDate.of(2027, 1, 20),
                recurrenceRule = "ANNUAL",
                version = 3L,
            ),
        )

        val service = CalendarService(eventRepo, spaceRepo, memberRepo, userRepo, authz, wsPublisher, notifService, clock)

        assertThrows(ConflictException::class.java) {
            service.updateEvent(
                userId = userA,
                coupleId = coupleId,
                eventId = eventId,
                expectedVersion = 2L,
                titleRaw = "Updated Birthday",
                descriptionRaw = null,
                allDay = null,
                localDate = null,
                startAt = null,
                endAt = null,
                recurrenceRuleRaw = null,
                reminderMinutesBefore = null,
            )
        }

        assertThrows(BadRequestException::class.java) {
            service.createEvent(
                userId = userA,
                coupleId = coupleId,
                titleRaw = "Missing Date",
                descriptionRaw = null,
                allDay = true,
                localDate = null,
                startAt = fixedNow,
                endAt = null,
                recurrenceRuleRaw = "NONE",
                reminderMinutesBefore = null,
            )
        }

        val outsider = UUID.randomUUID()
        assertThrows(ForbiddenException::class.java) {
            service.listEvents(outsider, coupleId)
        }
    }
}
