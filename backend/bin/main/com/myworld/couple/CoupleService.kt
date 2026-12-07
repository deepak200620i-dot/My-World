package com.myworld.couple

import com.myworld.config.AppAuthProperties
import com.myworld.identity.TokenCrypto
import com.myworld.identity.UserRepository
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.NotFoundException
import org.springframework.lang.Nullable
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

data class CoupleMemberDto(
    val userId: UUID,
    val displayName: String,
    val avatarObjectKey: String?,
    val role: String,
    val sharedNickname: String?,
    val joinedAt: Instant,
)

data class PendingInviteSummaryDto(
    val inviteId: UUID,
    val expiresAt: Instant,
    val createdAt: Instant,
)

data class CoupleSpaceDto(
    val id: UUID,
    val status: String,
    val relationshipStartAt: Instant?,
    val relationshipDateMode: String,
    val relationshipTimezone: String,
    val sharedThemeId: String,
    val loveClockThemeId: String,
    val version: Long,
    val members: List<CoupleMemberDto>,
    val activeInvite: PendingInviteSummaryDto?,
)

data class CreatedInviteResponse(
    val inviteId: UUID,
    val coupleId: UUID,
    val inviteCode: String,
    val expiresAt: Instant,
)

@Service
class CoupleService(
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val coupleInviteRepository: CoupleInviteRepository,
    private val userRepository: UserRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val props: AppAuthProperties,
    private val clock: Clock,
    @Nullable private val realtimeEventPublisher: RealtimeEventPublisher? = null,
) {

    @Transactional
    fun createCoupleSpace(userId: UUID): CoupleSpaceDto {
        val existing = coupleMemberRepository.findFirstByIdUserIdAndMembershipStatus(userId, "ACTIVE")
        if (existing != null) {
            throw ConflictException("ALREADY_IN_COUPLE", "You are already linked to an active couple space")
        }

        val now = clock.instant()
        val coupleId = UUID.randomUUID()
        val space = coupleSpaceRepository.save(
            CoupleSpaceEntity(
                id = coupleId,
                status = "PENDING_PARTNER",
                createdAt = now,
            ),
        )
        coupleMemberRepository.save(
            CoupleMemberEntity(
                id = CoupleMemberId(coupleId = coupleId, userId = userId),
                role = "CREATOR",
                membershipStatus = "ACTIVE",
                joinedAt = now,
            ),
        )
        return buildCoupleDto(space)
    }

    @Transactional
    fun createInvite(userId: UUID, coupleId: UUID): CreatedInviteResponse {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findByIdForUpdate(coupleId)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status == "UNLINKED") {
            throw ConflictException("COUPLE_UNLINKED", "Cannot create invites for an unlinked space")
        }

        val activeMembers = coupleMemberRepository.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
        if (activeMembers.size >= 2) {
            throw ConflictException("COUPLE_FULL", "This couple space already has two linked partners")
        }

        val now = clock.instant()
        val openInvites = coupleInviteRepository.findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(coupleId)
        openInvites.forEach { it.revokedAt = now }
        coupleInviteRepository.saveAll(openInvites)

        val rawCode = InviteCodeGenerator.generateCode()
        val expiresAt = now.plusSeconds(props.inviteTtlHours * 3600)
        val invite = coupleInviteRepository.save(
            CoupleInviteEntity(
                id = UUID.randomUUID(),
                coupleId = coupleId,
                inviterId = userId,
                tokenHash = TokenCrypto.sha256Hex(rawCode),
                expiresAt = expiresAt,
                createdAt = now,
            ),
        )
        return CreatedInviteResponse(
            inviteId = invite.id,
            coupleId = coupleId,
            inviteCode = rawCode,
            expiresAt = expiresAt,
        )
    }

    @Transactional
    fun revokeInvite(userId: UUID, coupleId: UUID, inviteId: UUID) {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val invite = coupleInviteRepository.findById(inviteId)
            .orElseThrow { NotFoundException("INVITE_NOT_FOUND", "Invite not found") }
        if (invite.coupleId != coupleId) {
            throw NotFoundException("INVITE_NOT_FOUND", "Invite not found in this couple space")
        }
        if (invite.usedAt != null) {
            throw ConflictException("INVITE_ALREADY_USED", "Invite has already been redeemed")
        }
        if (invite.revokedAt == null) {
            invite.revokedAt = clock.instant()
            coupleInviteRepository.save(invite)
        }
    }

    @Transactional
    fun joinCouple(userId: UUID, rawCode: String): CoupleSpaceDto {
        val existingMembership = coupleMemberRepository.findFirstByIdUserIdAndMembershipStatus(userId, "ACTIVE")
        if (existingMembership != null) {
            throw ConflictException("ALREADY_IN_COUPLE", "Leave your current couple space before joining another")
        }

        val normalized = try {
            InviteCodeGenerator.normalize(rawCode)
        } catch (_: IllegalArgumentException) {
            throw BadRequestException("INVALID_INVITE_FORMAT", "Invite code format is invalid")
        }

        val now = clock.instant()
        val invite = coupleInviteRepository.findByTokenHashForUpdate(TokenCrypto.sha256Hex(normalized))
            ?: throw NotFoundException("INVITE_INVALID", "Invite code is invalid or expired")

        if (invite.revokedAt != null || invite.usedAt != null || !invite.expiresAt.isAfter(now)) {
            throw BadRequestException("INVITE_INVALID", "Invite code is invalid, revoked, or expired")
        }
        if (invite.inviterId == userId) {
            throw BadRequestException("SELF_JOIN_FORBIDDEN", "You cannot redeem your own invite code")
        }

        val space = coupleSpaceRepository.findByIdForUpdate(invite.coupleId)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status == "UNLINKED") {
            throw ConflictException("COUPLE_UNLINKED", "This couple space is no longer active")
        }

        val activeMembers = coupleMemberRepository.findAllByIdCoupleIdAndMembershipStatus(space.id, "ACTIVE")
        if (activeMembers.size >= 2) {
            throw ConflictException("COUPLE_FULL", "This couple space already has two partners")
        }

        invite.usedByUserId = userId
        invite.usedAt = now
        coupleInviteRepository.save(invite)

        coupleMemberRepository.save(
            CoupleMemberEntity(
                id = CoupleMemberId(coupleId = space.id, userId = userId),
                role = "PARTNER",
                membershipStatus = "ACTIVE",
                joinedAt = now,
            ),
        )
        space.status = "ACTIVE"
        val saved = coupleSpaceRepository.save(space)
        return buildCoupleDto(saved)
    }

    @Transactional(readOnly = true)
    fun getCurrentCouple(userId: UUID): CoupleSpaceDto {
        val membership = coupleMemberRepository.findFirstByIdUserIdAndMembershipStatus(userId, "ACTIVE")
            ?: throw NotFoundException("NO_ACTIVE_COUPLE", "User is not linked to an active couple space")
        val space = coupleSpaceRepository.findById(membership.id.coupleId)
            .orElseThrow { NotFoundException("COUPLE_NOT_FOUND", "Couple space not found") }
        return buildCoupleDto(space)
    }

    @Transactional(readOnly = true)
    fun getCouple(userId: UUID, coupleId: UUID): CoupleSpaceDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findById(coupleId)
            .orElseThrow { NotFoundException("COUPLE_NOT_FOUND", "Couple space not found") }
        return buildCoupleDto(space)
    }

    @Transactional
    fun unlinkCouple(userId: UUID, coupleId: UUID, confirm: Boolean) {
        if (!confirm) {
            throw BadRequestException("CONFIRMATION_REQUIRED", "Explicit confirmation is required to unlink")
        }
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findByIdForUpdate(coupleId)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")

        val now = clock.instant()
        val activeMembers = coupleMemberRepository.findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
        activeMembers.forEach {
            it.membershipStatus = "LEFT"
            it.leftAt = now
        }
        coupleMemberRepository.saveAll(activeMembers)

        val openInvites = coupleInviteRepository.findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(coupleId)
        openInvites.forEach { it.revokedAt = now }
        coupleInviteRepository.saveAll(openInvites)

        space.status = "UNLINKED"
        space.unlinkedAt = now
        space.updatedAt = now
        coupleSpaceRepository.save(space)
    }

    @Transactional
    fun updateSettings(
        userId: UUID,
        coupleId: UUID,
        request: UpdateCoupleSettingsRequest,
    ): CoupleSpaceDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findByIdForUpdate(coupleId)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")

        if (space.status == "UNLINKED") {
            throw ConflictException("COUPLE_UNLINKED", "Cannot update settings for an unlinked space")
        }
        if (space.version != request.expectedVersion) {
            throw ConflictException(
                code = "VERSION_CONFLICT",
                message = "Shared settings were updated by your partner. Please refresh and try again.",
            )
        }

        request.loveClockThemeId?.let { themeId ->
            if (themeId !in CoupleThemes.LOVE_CLOCK_THEMES) {
                throw BadRequestException("INVALID_LOVE_CLOCK_THEME", "Unsupported Love Clock theme")
            }
            space.loveClockThemeId = themeId
        }

        request.sharedThemeId?.let { themeId ->
            if (themeId !in CoupleThemes.CHAT_THEMES) {
                throw BadRequestException("INVALID_CHAT_THEME", "Unsupported chat theme")
            }
            space.sharedThemeId = themeId
        }

        request.relationshipDateMode?.let { mode ->
            if (mode !in CoupleThemes.DATE_MODES) {
                throw BadRequestException("INVALID_DATE_MODE", "Unsupported relationship date mode")
            }
            space.relationshipDateMode = mode
        }

        request.relationshipTimezone?.let { tz ->
            try {
                ZoneId.of(tz)
            } catch (_: Exception) {
                throw BadRequestException("INVALID_TIMEZONE", "Invalid timezone ID")
            }
            space.relationshipTimezone = tz
        }

        if (request.clearRelationshipStart) {
            space.relationshipStartAt = null
        } else if (request.relationshipStartAt != null) {
            space.relationshipStartAt = request.relationshipStartAt
        }

        request.memberNicknames?.let { updates ->
            val activeMembers = coupleMemberRepository
                .findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
                .associateBy { it.id.userId }
            val modified = mutableListOf<CoupleMemberEntity>()
            for ((memberId, rawNick) in updates) {
                val member = activeMembers[memberId]
                    ?: throw BadRequestException("INVALID_MEMBER", "Target user is not an active member of this couple")
                val cleaned = rawNick?.trim()?.takeIf { it.isNotEmpty() }?.take(60)
                member.sharedNickname = cleaned
                modified.add(member)
            }
            if (modified.isNotEmpty()) {
                coupleMemberRepository.saveAll(modified)
            }
        }

        space.updatedAt = clock.instant()
        val saved = coupleSpaceRepository.save(space)
        val dto = buildCoupleDto(saved)
        realtimeEventPublisher?.publishToCouple(coupleId, "COUPLE_SETTINGS_UPDATED", dto)
        return dto
    }

    private fun buildCoupleDto(space: CoupleSpaceEntity): CoupleSpaceDto {
        val members = coupleMemberRepository.findAllByIdCoupleIdAndMembershipStatus(space.id, "ACTIVE")
        val usersById = userRepository.findAllById(members.map { it.id.userId }).associateBy { it.id }
        val memberDtos = members.map { m ->
            val u = usersById[m.id.userId]
            CoupleMemberDto(
                userId = m.id.userId,
                displayName = u?.displayName ?: "Partner",
                avatarObjectKey = u?.avatarObjectKey,
                role = m.role,
                sharedNickname = m.sharedNickname,
                joinedAt = m.joinedAt,
            )
        }
        val now = clock.instant()
        val activeInvite = coupleInviteRepository
            .findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(space.id)
            .firstOrNull { it.expiresAt.isAfter(now) }
            ?.let {
                PendingInviteSummaryDto(
                    inviteId = it.id,
                    expiresAt = it.expiresAt,
                    createdAt = it.createdAt,
                )
            }

        return CoupleSpaceDto(
            id = space.id,
            status = space.status,
            relationshipStartAt = space.relationshipStartAt,
            relationshipDateMode = space.relationshipDateMode,
            relationshipTimezone = space.relationshipTimezone,
            sharedThemeId = space.sharedThemeId,
            loveClockThemeId = space.loveClockThemeId,
            version = space.version,
            members = memberDtos,
            activeInvite = activeInvite,
        )
    }
}
