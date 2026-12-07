package com.myworld.identity

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "users")
class UserEntity(
    @Id
    val id: UUID,
    @Column(name = "google_sub", nullable = false, unique = true, length = 128)
    var googleSub: String,
    @Column(name = "email", nullable = false, length = 255)
    var email: String,
    @Column(name = "display_name", nullable = false, length = 80)
    var displayName: String,
    @Column(name = "avatar_object_key", length = 255)
    var avatarObjectKey: String? = null,
    @Column(name = "read_receipts_enabled", nullable = false)
    var readReceiptsEnabled: Boolean = true,
    @Column(name = "typing_indicators_enabled", nullable = false)
    var typingIndicatorsEnabled: Boolean = true,
    @Column(name = "account_status", nullable = false, length = 24)
    var accountStatus: String = "ACTIVE",
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "deleted_at")
    var deletedAt: Instant? = null,
)

interface UserRepository : JpaRepository<UserEntity, UUID> {
    fun findByGoogleSub(googleSub: String): UserEntity?
}

@Entity
@Table(name = "refresh_tokens")
class RefreshTokenEntity(
    @Id
    val id: UUID,
    @Column(name = "user_id", nullable = false)
    val userId: UUID,
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    val tokenHash: String,
    @Column(name = "device_id", nullable = false, length = 128)
    val deviceId: String,
    @Column(name = "token_family_id", nullable = false)
    val tokenFamilyId: UUID,
    @Column(name = "replaced_by_token_id")
    var replacedByTokenId: UUID? = null,
    @Column(name = "expires_at", nullable = false)
    val expiresAt: Instant,
    @Column(name = "revoked_at")
    var revokedAt: Instant? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
)

interface RefreshTokenRepository : JpaRepository<RefreshTokenEntity, UUID> {
    fun findByTokenHash(tokenHash: String): RefreshTokenEntity?
    fun findAllByTokenFamilyIdAndRevokedAtIsNull(tokenFamilyId: UUID): List<RefreshTokenEntity>
    fun findAllByUserIdAndRevokedAtIsNull(userId: UUID): List<RefreshTokenEntity>
}
