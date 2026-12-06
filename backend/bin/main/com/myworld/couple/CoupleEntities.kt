package com.myworld.couple

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.LockModeType
import jakarta.persistence.Table
import jakarta.persistence.Version
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.io.Serializable
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "couple_spaces")
class CoupleSpaceEntity(
    @Id
    val id: UUID,
    @Column(name = "status", nullable = false, length = 24)
    var status: String = "PENDING_PARTNER",
    @Column(name = "relationship_start_at")
    var relationshipStartAt: Instant? = null,
    @Column(name = "relationship_date_mode", nullable = false, length = 16)
    var relationshipDateMode: String = "DATE_ONLY",
    @Column(name = "relationship_timezone", nullable = false, length = 64)
    var relationshipTimezone: String = "UTC",
    @Column(name = "shared_theme_id", nullable = false, length = 48)
    var sharedThemeId: String = "pastel_rose",
    @Column(name = "love_clock_theme_id", nullable = false, length = 48)
    var loveClockThemeId: String = "pastel_dream",
    @Column(name = "next_message_seq", nullable = false)
    var nextMessageSeq: Long = 0,
    @Version
    @Column(name = "version", nullable = false)
    var version: Long = 0,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
    @Column(name = "unlinked_at")
    var unlinkedAt: Instant? = null,
)

@Embeddable
data class CoupleMemberId(
    @Column(name = "couple_id")
    val coupleId: UUID = UUID(0, 0),
    @Column(name = "user_id")
    val userId: UUID = UUID(0, 0),
) : Serializable

@Entity
@Table(name = "couple_members")
class CoupleMemberEntity(
    @EmbeddedId
    val id: CoupleMemberId,
    @Column(name = "role", nullable = false, length = 24)
    val role: String,
    @Column(name = "shared_nickname", length = 60)
    var sharedNickname: String? = null,
    @Column(name = "membership_status", nullable = false, length = 24)
    var membershipStatus: String = "ACTIVE",
    @Column(name = "joined_at", nullable = false)
    val joinedAt: Instant = Instant.now(),
    @Column(name = "left_at")
    var leftAt: Instant? = null,
)

@Entity
@Table(name = "couple_invites")
class CoupleInviteEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "inviter_id", nullable = false)
    val inviterId: UUID,
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    val tokenHash: String,
    @Column(name = "expires_at", nullable = false)
    val expiresAt: Instant,
    @Column(name = "used_by_user_id")
    var usedByUserId: UUID? = null,
    @Column(name = "used_at")
    var usedAt: Instant? = null,
    @Column(name = "revoked_at")
    var revokedAt: Instant? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
)

interface CoupleSpaceRepository : JpaRepository<CoupleSpaceEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CoupleSpaceEntity c WHERE c.id = :id")
    fun findByIdForUpdate(id: UUID): CoupleSpaceEntity?
}

interface CoupleMemberRepository : JpaRepository<CoupleMemberEntity, CoupleMemberId> {
    fun findFirstByIdUserIdAndMembershipStatus(userId: UUID, membershipStatus: String): CoupleMemberEntity?
    fun findAllByIdUserIdAndMembershipStatus(userId: UUID, membershipStatus: String): List<CoupleMemberEntity>
    fun findAllByIdCoupleIdAndMembershipStatus(coupleId: UUID, membershipStatus: String): List<CoupleMemberEntity>
    fun findByIdCoupleIdAndIdUserIdAndMembershipStatus(
        coupleId: UUID,
        userId: UUID,
        membershipStatus: String,
    ): CoupleMemberEntity?
}

interface CoupleInviteRepository : JpaRepository<CoupleInviteEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM CoupleInviteEntity i WHERE i.tokenHash = :tokenHash")
    fun findByTokenHashForUpdate(tokenHash: String): CoupleInviteEntity?

    fun findAllByCoupleIdAndUsedAtIsNullAndRevokedAtIsNull(coupleId: UUID): List<CoupleInviteEntity>
}
