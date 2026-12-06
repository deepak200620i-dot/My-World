package com.myworld.mood

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberEntity
import com.myworld.couple.CoupleMemberId
import com.myworld.couple.CoupleMemberRepository
import com.myworld.shared.BadRequestException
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

class MoodServiceTest {

    private val now = Instant.parse("2026-12-06T18:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `upsertMood computes END_OF_DAY expiry in user timezone and getActiveMoods hides expired`() {
        val moodRepo = mock<MoodStatusRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val userB = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))
        whenever(moodRepo.findByCoupleIdAndUserId(coupleId, userA)).thenReturn(null)
        whenever(moodRepo.save(any<MoodStatusEntity>())).thenAnswer { it.arguments[0] }

        val service = MoodService(moodRepo, authz, clock)
        val saved = service.upsertMood(
            userId = userA,
            coupleId = coupleId,
            moodCodeRaw = "MISSING_YOU",
            optionalText = "Counting down the days",
            expiryOptionRaw = "END_OF_DAY",
            timezoneId = "UTC",
        )

        assertEquals("MISSING_YOU", saved.moodCode)
        assertEquals(Instant.parse("2026-12-07T00:00:00Z"), saved.expiresAt)

        val expiredPartnerMood = MoodStatusEntity(
            id = UUID.randomUUID(),
            userId = userB,
            coupleId = coupleId,
            moodCode = "TIRED",
            expiresAt = now.minusSeconds(1),
            updatedAt = now.minusSeconds(3600),
        )
        val activeUserMood = MoodStatusEntity(
            id = UUID.randomUUID(),
            userId = userA,
            coupleId = coupleId,
            moodCode = "MISSING_YOU",
            expiresAt = saved.expiresAt,
            updatedAt = now,
        )
        whenever(moodRepo.findAllByCoupleId(coupleId)).thenReturn(listOf(expiredPartnerMood, activeUserMood))

        val activeList = service.getActiveMoods(userA, coupleId)
        assertEquals(1, activeList.size)
        assertEquals(userA, activeList.single().userId)
    }

    @Test
    fun `rejects invalid mood preset`() {
        val moodRepo = mock<MoodStatusRepository>()
        val memberRepo = mock<CoupleMemberRepository>()
        val authz = CoupleAuthorizationService(memberRepo)

        val userA = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        whenever(memberRepo.findByIdCoupleIdAndIdUserIdAndMembershipStatus(coupleId, userA, "ACTIVE"))
            .thenReturn(CoupleMemberEntity(CoupleMemberId(coupleId, userA), "CREATOR"))

        val service = MoodService(moodRepo, authz, clock)
        assertThrows(BadRequestException::class.java) {
            service.upsertMood(userA, coupleId, "UNKNOWN_MOOD", null, "HOURS_4", "UTC")
        }
    }
}
