package com.myworld.calling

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
import com.myworld.shared.ForbiddenException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class CallServiceTest {

    private val now = Instant.parse("2026-12-07T09:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `startCall emits RING, sends high-priority FCM, and mints ephemeral TURN credentials`() {
        val callRepo = mock<CallSessionRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val turnService = TurnCredentialService(
            AppCallingProperties(
                stunUrls = listOf("stun:stun.l.google.com:19302"),
                turnUrls = listOf("turn:turn.myworld.test:3478"),
                turnSharedSecret = "super-secret-coturn-hmac-key",
                turnTtlSeconds = 3600,
            ),
            clock,
        )
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")
        val memberB = CoupleMemberEntity(CoupleMemberId(coupleId, userB), "PARTNER")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(CoupleSpaceEntity(id = coupleId, status = "ACTIVE"))
        whenever(callRepo.findFirstByCoupleIdAndStatusIn(eq(coupleId), any())).thenReturn(null)
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE"))
            .thenReturn(listOf(memberA, memberB))
        whenever(callRepo.save(any<CallSessionEntity>())).thenAnswer { it.arguments[0] }
        whenever(userRepo.findById(userA)).thenReturn(Optional.of(UserEntity(userA, "sa", "a@t", "Alice")))

        val service = CallService(
            callRepo, spaceRepo, memberRepo, userRepo, authz, turnService, wsPublisher, notifService, clock,
        )
        val res = service.startCall(userA, coupleId, "VIDEO")

        assertEquals("RINGING", res.session.status)
        assertEquals(2, res.iceServers.size)
        assertNotNull(res.iceServers[1].username)
        assertTrue(res.iceServers[1].username!!.endsWith(":$userA"))
        assertNotNull(res.iceServers[1].credential)
        verify(wsPublisher).publishToCouple(eq(coupleId), eq("CALL_SIGNAL"), any())
        verify(notifService).notifyIncomingCall(userB, coupleId, res.session.id, "Alice", "VIDEO")
    }

    @Test
    fun `caller cannot answer own call and endCall transitions RINGING to MISSED`() {
        val callRepo = mock<CallSessionRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val turnService = TurnCredentialService(AppCallingProperties(), clock)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val callId = UUID.randomUUID()
        val ringing = CallSessionEntity(
            id = callId,
            coupleId = coupleId,
            callerId = userA,
            calleeId = userB,
            callType = "AUDIO",
            status = "RINGING",
        )

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))
        whenever(callRepo.findById(callId)).thenReturn(Optional.of(ringing))
        whenever(callRepo.save(any<CallSessionEntity>())).thenAnswer { it.arguments[0] }

        val service = CallService(
            callRepo, spaceRepo, memberRepo, userRepo, authz, turnService, wsPublisher, notifService, clock,
        )
        assertThrows(ForbiddenException::class.java) {
            service.answerCall(userA, coupleId, callId)
        }

        val ended = service.endCall(userA, coupleId, callId, null)
        assertEquals("MISSED", ended.status)
        assertEquals("CANCELLED", ended.endReason)
    }

    @Test
    fun `rejects second call while another is ACTIVE`() {
        val callRepo = mock<CallSessionRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val turnService = TurnCredentialService(AppCallingProperties(), clock)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(CoupleSpaceEntity(id = coupleId, status = "ACTIVE"))
        whenever(callRepo.findFirstByCoupleIdAndStatusIn(eq(coupleId), any())).thenReturn(
            CallSessionEntity(UUID.randomUUID(), coupleId, userA, userB, "AUDIO", status = "ACTIVE"),
        )

        val service = CallService(
            callRepo, spaceRepo, memberRepo, userRepo, authz, turnService, wsPublisher, notifService, clock,
        )
        assertThrows(ConflictException::class.java) {
            service.startCall(userA, coupleId, "AUDIO")
        }
    }
}
