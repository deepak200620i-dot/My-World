package com.myworld.couple

import com.myworld.shared.ForbiddenException
import org.springframework.stereotype.Service
import java.security.SecureRandom
import java.util.UUID

/**
 * Central ABAC guard used by every couple-scoped endpoint and WebSocket handler.
 */
@Service
class CoupleAuthorizationService(
    private val coupleMemberRepository: CoupleMemberRepository,
) {
    fun requireActiveMember(userId: UUID, coupleId: UUID): CoupleMemberEntity {
        return coupleMemberRepository.findByIdCoupleIdAndIdUserIdAndMembershipStatus(
            coupleId = coupleId,
            userId = userId,
            membershipStatus = "ACTIVE",
        ) ?: throw ForbiddenException("NOT_COUPLE_MEMBER", "Active membership in this couple space is required")
    }
}

object InviteCodeGenerator {
    // Unambiguous alphabet excluding 0/O and 1/I/L to reduce partner typing errors.
    private const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    private val random = SecureRandom()

    fun generateCode(): String {
        val chars = CharArray(8) { ALPHABET[random.nextInt(ALPHABET.length)] }
        return "MW-${chars.concatToString(0, 4)}-${chars.concatToString(4, 8)}"
    }

    fun normalize(raw: String): String {
        val compact = raw.uppercase().replace("-", "").replace(" ", "").trim()
        val body = if (compact.startsWith("MW") && compact.length == 10) {
            compact.removePrefix("MW")
        } else {
            compact
        }
        require(body.length == 8 && body.all { it in ALPHABET }) {
            "Invite code must contain 8 valid characters"
        }
        return "MW-${body.substring(0, 4)}-${body.substring(4, 8)}"
    }
}
