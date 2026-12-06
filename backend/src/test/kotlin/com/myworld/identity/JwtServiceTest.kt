package com.myworld.identity

import com.myworld.config.AppAuthProperties
import com.myworld.shared.UnauthorizedException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class JwtServiceTest {

    private val secret = "test-only-signing-secret-must-be-at-least-32-bytes-long"

    @Test
    fun `issues and verifies access token`() {
        val now = Instant.parse("2026-12-06T12:00:00Z")
        val service = JwtService(
            props = AppAuthProperties(jwtSecret = secret, accessTokenTtlMinutes = 15),
            clock = Clock.fixed(now, ZoneOffset.UTC),
        )
        val userId = UUID.randomUUID()
        val token = service.issueAccessToken(userId, "alice@example.com")
        val parsed = service.parseAndVerify(token)

        assertEquals(userId, parsed.userId)
        assertEquals("alice@example.com", parsed.email)
    }

    @Test
    fun `rejects expired access token`() {
        val issuedAt = Instant.parse("2026-12-06T12:00:00Z")
        val issuer = JwtService(
            props = AppAuthProperties(jwtSecret = secret, accessTokenTtlMinutes = 15),
            clock = Clock.fixed(issuedAt, ZoneOffset.UTC),
        )
        val verifierLater = JwtService(
            props = AppAuthProperties(jwtSecret = secret, accessTokenTtlMinutes = 15),
            clock = Clock.fixed(issuedAt.plusSeconds(901), ZoneOffset.UTC),
        )
        val token = issuer.issueAccessToken(UUID.randomUUID(), "alice@example.com")
        assertThrows(UnauthorizedException::class.java) {
            verifierLater.parseAndVerify(token)
        }
    }

    @Test
    fun `rejects tampered token signature`() {
        val service = JwtService(
            props = AppAuthProperties(jwtSecret = secret),
            clock = Clock.systemUTC(),
        )
        val token = service.issueAccessToken(UUID.randomUUID(), "alice@example.com")
        val tampered = token.dropLast(4) + "AAAA"
        assertThrows(UnauthorizedException::class.java) {
            service.parseAndVerify(tampered)
        }
    }
}
