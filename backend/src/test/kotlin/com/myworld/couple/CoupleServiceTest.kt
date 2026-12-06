package com.myworld.couple

import com.myworld.config.AppAuthProperties
import com.myworld.identity.TokenCrypto
import com.myworld.identity.UserEntity
import com.myworld.identity.UserRepository
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.ForbiddenException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class CoupleServiceTest {

    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val props = AppAuthProperties(
        jwtSecret = "test-only-signing-secret-must-be-at-least-32-bytes-long",
        inviteTtlHours = 24,
    )

    @Test
    fun `create couple fails with 409 if user already has an active couple`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userId = UUID.randomUUID()
        whenever(memberRepo.findFirstByIdUserIdAndMembershipStatus(userId, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(UUID.randomUUID(), userId), "CREATOR"))

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        assertThrows(ConflictException::class.java) {
            service.createCoupleSpace(userId)
        }
    }

    @Test
    fun `invite creation hashes code and partner join activates couple`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val space = CoupleSpaceEntity(id = coupleId, status = "PENDING_PARTNER", createdAt = now)
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), role = "CREATOR")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(space)
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE"))
            .thenReturn(listOf(memberA))
        whenever(inviteRepo.findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(coupleId))
            .thenReturn(emptyList())

        lateinit var savedInvite: CoupleInviteEntity
        whenever(inviteRepo.save(any<CoupleInviteEntity>())).thenAnswer {
            savedInvite = it.arguments[0] as CoupleInviteEntity
            savedInvite
        }

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        val inviteResp = service.createInvite(userA, coupleId)

        assertNotEquals(inviteResp.inviteCode, savedInvite.tokenHash)
        assertEquals(TokenCrypto.sha256Hex(inviteResp.inviteCode), savedInvite.tokenHash)

        // Partner B joins with lowercase / space-normalized code
        whenever(memberRepo.findFirstByIdUserIdAndMembershipStatus(userB, "ACTIVE")).thenReturn(null)
        whenever(inviteRepo.findByTokenHashForUpdate(savedInvite.tokenHash)).thenReturn(savedInvite)
        val memberB = CoupleMemberEntity(CoupleMemberId(coupleId, userB), role = "PARTNER")
        whenever(memberRepo.save(any<CoupleMemberEntity>())).thenReturn(memberB)
        whenever(spaceRepo.save(any<CoupleSpaceEntity>())).thenAnswer { it.arguments[0] }
        whenever(userRepo.findAllById(any())).thenReturn(
            listOf(
                UserEntity(userA, "sub-a", "a@example.com", "Alice"),
                UserEntity(userB, "sub-b", "b@example.com", "Bob"),
            ),
        )
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE"))
            .thenReturn(listOf(memberA), listOf(memberA, memberB))

        val joined = service.joinCouple(userB, inviteResp.inviteCode.lowercase().replace("-", " "))
        assertEquals("ACTIVE", joined.status)
        assertEquals(2, joined.members.size)
        assertNotNull(savedInvite.usedAt)
        assertEquals(userB, savedInvite.usedByUserId)
    }

    @Test
    fun `inviter cannot redeem own invite code`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val code = "MW-2345-6789"
        val invite = CoupleInviteEntity(
            id = UUID.randomUUID(),
            coupleId = UUID.randomUUID(),
            inviterId = userA,
            tokenHash = TokenCrypto.sha256Hex(code),
            expiresAt = now.plusSeconds(3600),
        )
        whenever(memberRepo.findFirstByIdUserIdAndMembershipStatus(userA, "ACTIVE")).thenReturn(null)
        whenever(inviteRepo.findByTokenHashForUpdate(invite.tokenHash)).thenReturn(invite)

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        assertThrows(BadRequestException::class.java) {
            service.joinCouple(userA, code)
        }
    }

    @Test
    fun `non-member gets 403 when accessing couple space`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val stranger = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, stranger, "ACTIVE"))
            .thenReturn(null)

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        assertThrows(ForbiddenException::class.java) {
            service.getCouple(stranger, coupleId)
        }
    }

    @Test
    fun `unlink requires explicit confirmation and marks space unlinked`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val space = CoupleSpaceEntity(id = coupleId, status = "ACTIVE")
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(space)
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE"))
            .thenReturn(listOf(memberA))
        whenever(inviteRepo.findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(coupleId))
            .thenReturn(emptyList())

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        assertThrows(BadRequestException::class.java) {
            service.unlinkCouple(userA, coupleId, confirm = false)
        }

        service.unlinkCouple(userA, coupleId, confirm = true)
        assertEquals("UNLINKED", space.status)
        assertEquals("LEFT", memberA.membershipStatus)
    }
}
