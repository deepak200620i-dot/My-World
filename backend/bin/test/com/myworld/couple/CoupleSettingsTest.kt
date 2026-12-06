package com.myworld.couple

import com.myworld.config.AppAuthProperties
import com.myworld.identity.UserEntity
import com.myworld.identity.UserRepository
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class CoupleSettingsTest {

    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val props = AppAuthProperties(jwtSecret = "test-only-signing-secret-must-be-at-least-32-bytes-long")

    @Test
    fun `updates themes, relationship start, and shared nicknames when expectedVersion matches`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val space = CoupleSpaceEntity(id = coupleId, status = "ACTIVE", version = 3L, createdAt = now)
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")
        val memberB = CoupleMemberEntity(CoupleMemberId(coupleId, userB), "PARTNER")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(space)
        whenever(memberRepo.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE"))
            .thenReturn(listOf(memberA, memberB))
        whenever(memberRepo.saveAll(any<List<CoupleMemberEntity>>())).thenAnswer { it.arguments[0] }
        whenever(spaceRepo.save(any<CoupleSpaceEntity>())).thenAnswer { it.arguments[0] }
        whenever(inviteRepo.findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(coupleId)).thenReturn(emptyList())
        whenever(userRepo.findAllById(any())).thenReturn(
            listOf(
                UserEntity(userA, "sa", "a@test", "Alice"),
                UserEntity(userB, "sb", "b@test", "Bob"),
            ),
        )

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        val anniversary = Instant.parse("2024-02-14T00:00:00Z")
        val updated = service.updateSettings(
            userId = userA,
            coupleId = coupleId,
            request = UpdateCoupleSettingsRequest(
                expectedVersion = 3L,
                relationshipStartAt = anniversary,
                relationshipDateMode = "DATE_ONLY",
                relationshipTimezone = "Asia/Kolkata",
                loveClockThemeId = "starlight",
                sharedThemeId = "midnight_ink",
                memberNicknames = mapOf(userB to "  Sunshine  "),
            ),
        )

        assertEquals("starlight", updated.loveClockThemeId)
        assertEquals("midnight_ink", updated.sharedThemeId)
        assertEquals("Asia/Kolkata", updated.relationshipTimezone)
        assertEquals(anniversary, updated.relationshipStartAt)
        assertEquals("Sunshine", memberB.sharedNickname)
    }

    @Test
    fun `rejects stale expectedVersion with 409 conflict`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val space = CoupleSpaceEntity(id = coupleId, status = "ACTIVE", version = 5L)
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(space)

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        assertThrows(ConflictException::class.java) {
            service.updateSettings(
                userId = userA,
                coupleId = coupleId,
                request = UpdateCoupleSettingsRequest(expectedVersion = 4L, loveClockThemeId = "starlight"),
            )
        }
    }

    @Test
    fun `rejects unknown love clock theme`() {
        val spaceRepo = mock<CoupleSpaceRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val inviteRepo = mock<CoupleInviteRepository>()
        val userRepo = mock<UserRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val space = CoupleSpaceEntity(id = coupleId, status = "ACTIVE", version = 0L)
        val memberA = CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR")

        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(memberA)
        whenever(spaceRepo.findByIdForUpdate(coupleId)).thenReturn(space)

        val service = CoupleService(spaceRepo, memberRepo, inviteRepo, userRepo, authz, props, clock)
        assertThrows(BadRequestException::class.java) {
            service.updateSettings(
                userId = userA,
                coupleId = coupleId,
                request = UpdateCoupleSettingsRequest(expectedVersion = 0L, loveClockThemeId = "unsupported_theme"),
            )
        }
    }
}
