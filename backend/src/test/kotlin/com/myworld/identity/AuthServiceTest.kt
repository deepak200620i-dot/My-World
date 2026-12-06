package com.myworld.identity

import com.myworld.config.AppAuthProperties
import com.myworld.shared.UnauthorizedException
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

class AuthServiceTest {

    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val props = AppAuthProperties(
        jwtSecret = "test-only-signing-secret-must-be-at-least-32-bytes-long",
        accessTokenTtlMinutes = 15,
        refreshTokenTtlDays = 30,
    )

    @Test
    fun `google sign in creates user and refresh token`() {
        val verifier = mock<GoogleTokenVerifier>()
        val userRepo = mock<UserRepository>()
        val refreshRepo = mock<RefreshTokenRepository>()
        val jwtService = JwtService(props, clock)

        whenever(verifier.verify("id-tok")).thenReturn(
            VerifiedGoogleUser("sub-1", "a@example.com", "Alice", null),
        )
        whenever(userRepo.findByGoogleSub("sub-1")).thenReturn(null)
        whenever(userRepo.save(any<UserEntity>())).thenAnswer { it.arguments[0] }
        whenever(refreshRepo.save(any<RefreshTokenEntity>())).thenAnswer { it.arguments[0] }

        val service = AuthService(verifier, userRepo, refreshRepo, jwtService, props, clock)
        val res = service.signInWithGoogle("id-tok", "pixel-7")

        assertEquals("Alice", res.user.displayName)
        assertNotNull(res.accessToken)
        assertNotNull(res.refreshToken)
    }

    @Test
    fun `refresh token rotation revokes family on reuse`() {
        val verifier = mock<GoogleTokenVerifier>()
        val userRepo = mock<UserRepository>()
        val refreshRepo = mock<RefreshTokenRepository>()
        val jwtService = JwtService(props, clock)

        val userId = UUID.randomUUID()
        val familyId = UUID.randomUUID()
        val rawUsedToken = "used-refresh-token"
        val usedEntity = RefreshTokenEntity(
            id = UUID.randomUUID(),
            userId = userId,
            tokenHash = TokenCrypto.sha256Hex(rawUsedToken),
            deviceId = "pixel",
            tokenFamilyId = familyId,
            expiresAt = now.plusSeconds(3600),
            revokedAt = now.minusSeconds(10),
        )
        val activeSibling = RefreshTokenEntity(
            id = UUID.randomUUID(),
            userId = userId,
            tokenHash = "sibling-hash",
            deviceId = "pixel",
            tokenFamilyId = familyId,
            expiresAt = now.plusSeconds(3600),
            revokedAt = null,
        )

        whenever(refreshRepo.findByTokenHash(TokenCrypto.sha256Hex(rawUsedToken))).thenReturn(usedEntity)
        whenever(refreshRepo.findAllByTokenFamilyIdAndRevokedAtIsNull(familyId)).thenReturn(listOf(activeSibling))

        val service = AuthService(verifier, userRepo, refreshRepo, jwtService, props, clock)
        assertThrows(UnauthorizedException::class.java) {
            service.refresh(rawUsedToken)
        }
        assertNotNull(activeSibling.revokedAt)
    }

    @Test
    fun `valid refresh rotates to a new token`() {
        val verifier = mock<GoogleTokenVerifier>()
        val userRepo = mock<UserRepository>()
        val refreshRepo = mock<RefreshTokenRepository>()
        val jwtService = JwtService(props, clock)

        val userId = UUID.randomUUID()
        val rawToken = "valid-refresh-token"
        val stored = RefreshTokenEntity(
            id = UUID.randomUUID(),
            userId = userId,
            tokenHash = TokenCrypto.sha256Hex(rawToken),
            deviceId = "pixel",
            tokenFamilyId = UUID.randomUUID(),
            expiresAt = now.plusSeconds(3600),
            revokedAt = null,
        )
        val user = UserEntity(
            id = userId,
            googleSub = "sub-1",
            email = "a@example.com",
            displayName = "Alice",
        )

        whenever(refreshRepo.findByTokenHash(TokenCrypto.sha256Hex(rawToken))).thenReturn(stored)
        whenever(userRepo.findById(userId)).thenReturn(Optional.of(user))
        whenever(refreshRepo.save(any<RefreshTokenEntity>())).thenAnswer { it.arguments[0] }

        val service = AuthService(verifier, userRepo, refreshRepo, jwtService, props, clock)
        val res = service.refresh(rawToken)

        assertNotEquals(rawToken, res.refreshToken)
        assertNotNull(stored.revokedAt)
        assertNotNull(stored.replacedByTokenId)
    }
}
