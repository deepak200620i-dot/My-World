package com.myworld.identity

import com.myworld.config.AppAuthProperties
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.shared.NotFoundException
import com.myworld.shared.UnauthorizedException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

data class AuthTokensResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val user: UserProfileDto,
)

data class UserProfileDto(
    val id: UUID,
    val email: String,
    val displayName: String,
    val avatarObjectKey: String?,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
)

data class PrivacySettingsDto(
    val readReceiptsEnabled: Boolean,
    val typingIndicatorsEnabled: Boolean,
)

@Service
class AuthService(
    private val googleTokenVerifier: GoogleTokenVerifier,
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val jwtService: JwtService,
    private val props: AppAuthProperties,
    private val clock: Clock,
) {

    @Transactional
    fun signInWithGoogle(
        idToken: String,
        deviceId: String,
    ): AuthTokensResponse {
        val verified = googleTokenVerifier.verify(idToken)
        val now = clock.instant()

        val existing = userRepository.findByGoogleSub(verified.subject)
        val user = if (existing != null) {
            if (existing.accountStatus != "ACTIVE") {
                throw UnauthorizedException("ACCOUNT_DELETED", "This account is no longer active")
            }
            existing.email = verified.email
            userRepository.save(existing)
        } else {
            userRepository.save(
                UserEntity(
                    id = UUID.randomUUID(),
                    googleSub = verified.subject,
                    email = verified.email,
                    displayName = verified.displayName,
                    accountStatus = "ACTIVE",
                    createdAt = now,
                ),
            )
        }

        val rawRefresh = TokenCrypto.generateOpaqueToken()
        refreshTokenRepository.save(
            RefreshTokenEntity(
                id = UUID.randomUUID(),
                userId = user.id,
                tokenHash = TokenCrypto.sha256Hex(rawRefresh),
                deviceId = deviceId.take(128),
                tokenFamilyId = UUID.randomUUID(),
                expiresAt = now.plusSeconds(props.refreshTokenTtlDays * 86_400),
                createdAt = now,
            ),
        )

        val accessToken = jwtService.issueAccessToken(user.id, user.email)
        return AuthTokensResponse(
            accessToken = accessToken,
            refreshToken = rawRefresh,
            expiresInSeconds = props.accessTokenTtlMinutes * 60,
            user = user.toDto(),
        )
    }

    @Transactional
    fun refresh(rawRefreshToken: String): AuthTokensResponse {
        val now = clock.instant()
        val hash = TokenCrypto.sha256Hex(rawRefreshToken)
        val stored = refreshTokenRepository.findByTokenHash(hash)
            ?: throw UnauthorizedException("INVALID_REFRESH_TOKEN", "Invalid refresh token")

        if (stored.revokedAt != null) {
            // Reuse detection: revoke all active tokens in this family immediately.
            val familyTokens = refreshTokenRepository.findAllByTokenFamilyIdAndRevokedAtIsNull(stored.tokenFamilyId)
            familyTokens.forEach { it.revokedAt = now }
            refreshTokenRepository.saveAll(familyTokens)
            throw UnauthorizedException("REFRESH_TOKEN_REUSED", "Session revoked due to token reuse")
        }

        if (!stored.expiresAt.isAfter(now)) {
            stored.revokedAt = now
            refreshTokenRepository.save(stored)
            throw UnauthorizedException("REFRESH_TOKEN_EXPIRED", "Refresh token expired")
        }

        val user = userRepository.findById(stored.userId)
            .orElseThrow { UnauthorizedException("USER_NOT_FOUND", "User not found") }
        if (user.accountStatus != "ACTIVE") {
            throw UnauthorizedException("ACCOUNT_DELETED", "This account is no longer active")
        }

        val nextRawRefresh = TokenCrypto.generateOpaqueToken()
        val nextId = UUID.randomUUID()
        stored.revokedAt = now
        stored.replacedByTokenId = nextId
        refreshTokenRepository.save(stored)

        refreshTokenRepository.save(
            RefreshTokenEntity(
                id = nextId,
                userId = user.id,
                tokenHash = TokenCrypto.sha256Hex(nextRawRefresh),
                deviceId = stored.deviceId,
                tokenFamilyId = stored.tokenFamilyId,
                expiresAt = now.plusSeconds(props.refreshTokenTtlDays * 86_400),
                createdAt = now,
            ),
        )

        return AuthTokensResponse(
            accessToken = jwtService.issueAccessToken(user.id, user.email),
            refreshToken = nextRawRefresh,
            expiresInSeconds = props.accessTokenTtlMinutes * 60,
            user = user.toDto(),
        )
    }

    @Transactional
    fun logout(userId: UUID, rawRefreshToken: String?) {
        val now = clock.instant()
        if (!rawRefreshToken.isNullOrBlank()) {
            val stored = refreshTokenRepository.findByTokenHash(TokenCrypto.sha256Hex(rawRefreshToken))
            if (stored != null && stored.userId == userId && stored.revokedAt == null) {
                stored.revokedAt = now
                refreshTokenRepository.save(stored)
            }
        }
    }
}

@Service
class UserService(
    private val userRepository: UserRepository,
    private val refreshTokenRepository: RefreshTokenRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val clock: Clock,
) {
    fun getMe(userId: UUID): UserProfileDto {
        val user = userRepository.findById(userId)
            .orElseThrow { NotFoundException("USER_NOT_FOUND", "User not found") }
        return user.toDto()
    }

    @Transactional
    fun updateDisplayName(userId: UUID, displayName: String): UserProfileDto {
        val user = userRepository.findById(userId)
            .orElseThrow { NotFoundException("USER_NOT_FOUND", "User not found") }
        user.displayName = displayName.trim().take(80)
        return userRepository.save(user).toDto()
    }

    @Transactional
    fun updatePrivacy(userId: UUID, readReceiptsEnabled: Boolean?, typingIndicatorsEnabled: Boolean?): PrivacySettingsDto {
        val user = userRepository.findById(userId)
            .orElseThrow { NotFoundException("USER_NOT_FOUND", "User not found") }
        readReceiptsEnabled?.let { user.readReceiptsEnabled = it }
        typingIndicatorsEnabled?.let { user.typingIndicatorsEnabled = it }
        val saved = userRepository.save(user)
        return PrivacySettingsDto(
            readReceiptsEnabled = saved.readReceiptsEnabled,
            typingIndicatorsEnabled = saved.typingIndicatorsEnabled,
        )
    }

    @Transactional
    fun deleteAccount(userId: UUID) {
        val now = clock.instant()
        val user = userRepository.findById(userId)
            .orElseThrow { NotFoundException("USER_NOT_FOUND", "User not found") }

        val activeMemberships = coupleMemberRepository.findAllByIdUserIdAndMembershipStatus(userId, "ACTIVE")
        for (member in activeMemberships) {
            val allMembers = coupleMemberRepository.findAllByIdCoupleIdAndMembershipStatus(member.id.coupleId, "ACTIVE")
            allMembers.forEach {
                it.membershipStatus = "LEFT"
                it.leftAt = now
            }
            coupleMemberRepository.saveAll(allMembers)
            coupleSpaceRepository.findById(member.id.coupleId).ifPresent { space ->
                space.status = "UNLINKED"
                space.unlinkedAt = now
                coupleSpaceRepository.save(space)
            }
        }

        val activeTokens = refreshTokenRepository.findAllByUserIdAndRevokedAtIsNull(userId)
        activeTokens.forEach { it.revokedAt = now }
        refreshTokenRepository.saveAll(activeTokens)

        user.accountStatus = "DELETED"
        user.deletedAt = now
        user.displayName = "Deleted User"
        user.email = "deleted-${user.id}@deleted.local"
        user.googleSub = "deleted-${user.id}"
        user.avatarObjectKey = null
        userRepository.save(user)
    }
}

fun UserEntity.toDto(): UserProfileDto = UserProfileDto(
    id = id,
    email = email,
    displayName = displayName,
    avatarObjectKey = avatarObjectKey,
    readReceiptsEnabled = readReceiptsEnabled,
    typingIndicatorsEnabled = typingIndicatorsEnabled,
)
