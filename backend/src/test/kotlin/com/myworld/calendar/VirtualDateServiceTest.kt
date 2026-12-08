package com.myworld.calendar

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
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
import com.myworld.shared.ConflictException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class VirtualDateServiceTest {

    private val now = Instant.parse("2026-12-08T18:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val objectMapper: ObjectMapper = jacksonObjectMapper()

    @Test
    fun `create, start, and complete virtual date enforces valid transitions and broadcasts STOMP events`() {
        val dateRepo = mock<VirtualDateRepository>()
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
        whenever(userRepo.findById(userA)).thenReturn(Optional.of(UserEntity(userA, "sa", "a@t.com", "Alice")))
        whenever(userRepo.findById(userB)).thenReturn(Optional.of(UserEntity(userB, "sb", "b@t.com", "Bob")))

        var stored: VirtualDateEntity? = null
        whenever(dateRepo.save(any<VirtualDateEntity>())).thenAnswer {
            stored = it.arguments[0] as VirtualDateEntity
            stored
        }
        whenever(dateRepo.findByIdAndCoupleId(any(), eq(coupleId))).thenAnswer { stored }

        val service = VirtualDateService(
            dateRepo, spaceRepo, memberRepo, userRepo, authz, wsPublisher, notifService, objectMapper, clock,
        )

        val created = service.createDate(
            userId = userA,
            coupleId = coupleId,
            titleRaw = "Friday Cozy Quiz Night",
            scheduledAt = now.plusSeconds(3600),
            activityTypeRaw = "SHARED_QUIZ",
            descriptionRaw = "Let's play our quiz deck over tea",
            checklistItems = listOf(ChecklistItemDto("c1", "Brew herbal tea", false)),
        )
        assertEquals("PLANNED", created.status)
        assertEquals(1, created.checklistItems.size)

        val started = service.transitionStatus(userB, coupleId, created.id, VirtualDateStatus.ACTIVE)
        assertEquals("ACTIVE", started.status)
        assertEquals(2L, started.version)

        val completed = service.transitionStatus(userA, coupleId, created.id, VirtualDateStatus.COMPLETED)
        assertEquals("COMPLETED", completed.status)
        assertNotNull(completed.completedAt)
        assertEquals(3L, completed.version)

        assertThrows(ConflictException::class.java) {
            service.transitionStatus(userA, coupleId, created.id, VirtualDateStatus.ACTIVE)
        }

        verify(wsPublisher, times(3)).publishToCouple(eq(coupleId), eq("VIRTUAL_DATE_CHANGED"), any())
    }

    @Test
    fun `activity bank provides curated decks for all 6 activity types`() {
        val service = VirtualDateService(
            mock(), mock(), mock(), mock(), mock(), mock(), mock(), objectMapper, clock,
        )
        val bank = service.getActivityBank()
        assertEquals(6, bank.size)
        val types = bank.map { it.activityType }.toSet()
        assertTrue(VirtualDateActivityType.entries.all { it.name in types })
        assertTrue(bank.all { it.items.isNotEmpty() })
    }
}
