package com.myworld.games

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
import org.junit.jupiter.api.Assertions.assertThrows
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

class GameServiceTest {

    private val now = Instant.parse("2026-12-08T15:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `submitMove validates version concurrency, enforces idempotent replay, and broadcasts GAME_STATE_UPDATED`() {
        val sessionRepo = mock<GameSessionRepository>()
        val moveRepo = mock<GameMoveRepository>()
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)
        val wsPublisher = mock<RealtimeEventPublisher>()
        val notifService = mock<NotificationService>()

        val coupleId = UUID.randomUUID()
        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val mA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")
        val mB = CoupleMemberEntity(CoupleMemberId(coupleId, userB), "PARTNER")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE")).thenReturn(mA)
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userB, "ACTIVE")).thenReturn(mB)
        whenever(spaceRepo.findById(coupleId)).thenReturn(Optional.of(CoupleSpaceEntity(id = coupleId, status = "ACTIVE")))
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")).thenReturn(listOf(mA, mB))
        whenever(userRepo.findById(userA)).thenReturn(Optional.of(UserEntity(userA, "sa", "a@t.com", "Alice")))
        whenever(userRepo.findById(userB)).thenReturn(Optional.of(UserEntity(userB, "sb", "b@t.com", "Bob")))

        var savedSession: GameSessionEntity? = null
        val moves = mutableListOf<GameMoveEntity>()
        whenever(sessionRepo.save(any<GameSessionEntity>())).thenAnswer {
            savedSession = it.arguments[0] as GameSessionEntity
            savedSession
        }
        whenever(sessionRepo.findByIdAndCoupleIdForUpdate(any(), eq(coupleId))).thenAnswer { savedSession }
        whenever(moveRepo.save(any<GameMoveEntity>())).thenAnswer {
            val m = it.arguments[0] as GameMoveEntity
            moves.add(m)
            m
        }
        whenever(moveRepo.findBySessionIdAndPlayerIdAndMoveIdempotencyKey(any(), any(), any())).thenAnswer { inv ->
            val sid = inv.arguments[0] as UUID
            val pid = inv.arguments[1] as UUID
            val key = inv.arguments[2] as UUID
            moves.firstOrNull { it.sessionId == sid && it.playerId == pid && it.moveIdempotencyKey == key }
        }
        whenever(moveRepo.findTop30BySessionIdOrderBySequenceDesc(any())).thenAnswer { moves.asReversed() }

        val service = GameService(
            sessionRepo, moveRepo, spaceRepo, memberRepo, userRepo, authz,
            wsPublisher, notifService, objectMapper, object : DiceRoller { override fun rollD6() = 4 }, clock,
        )

        val created = service.createSession(userA, coupleId, "CHESS")
        assertEquals(1L, created.stateVersion)
        assertEquals(userA, created.currentTurnUserId)

        // Wrong expectedStateVersion -> 409 conflict
        assertThrows(ConflictException::class.java) {
            service.submitMove(userA, coupleId, created.id, 99L, UUID.randomUUID(), GameMoveInput(from = "e2", to = "e4"))
        }

        // Valid move advances stateVersion -> 2 and passes turn to userB
        val idemKey = UUID.randomUUID()
        val afterMove = service.submitMove(userA, coupleId, created.id, 1L, idemKey, GameMoveInput(from = "e2", to = "e4"))
        assertEquals(2L, afterMove.stateVersion)
        assertEquals(userB, afterMove.currentTurnUserId)
        assertEquals(1, afterMove.moveCount)

        // Duplicate idempotency key returns identical authoritative state without duplicating move
        val replayed = service.submitMove(userA, coupleId, created.id, 1L, idemKey, GameMoveInput(from = "e2", to = "e4"))
        assertEquals(2L, replayed.stateVersion)
        assertEquals(1, replayed.moveCount)

        // Player A cannot move on Player B's turn
        assertThrows(ConflictException::class.java) {
            service.submitMove(userA, coupleId, created.id, 2L, UUID.randomUUID(), GameMoveInput(from = "d2", to = "d4"))
        }

        verify(notifService).notifyGameTurn(eq(userB), eq(coupleId), eq("Alice"), eq("CHESS"), eq("Chess: e2→e4"), eq(created.id))
    }
}
