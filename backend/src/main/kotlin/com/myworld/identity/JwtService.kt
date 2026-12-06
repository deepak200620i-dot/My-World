package com.myworld.identity

import com.myworld.config.AppAuthProperties
import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.UnauthorizedException
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.MACSigner
import com.nimbusds.jose.crypto.MACVerifier
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import org.springframework.stereotype.Service
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.util.Base64
import java.util.Date
import java.util.UUID

@Service
class JwtService(
    private val props: AppAuthProperties,
    private val clock: Clock,
) {
    private val signingKeyBytes: ByteArray by lazy {
        val raw = props.jwtSecret.toByteArray(StandardCharsets.UTF_8)
        require(raw.size >= 32) {
            "app.auth.jwt-secret (JWT_SIGNING_SECRET) must be at least 32 bytes"
        }
        raw
    }

    fun issueAccessToken(userId: UUID, email: String): String {
        val now = clock.instant()
        val exp = now.plusSeconds(props.accessTokenTtlMinutes * 60)
        val claims = JWTClaimsSet.Builder()
            .subject(userId.toString())
            .claim("email", email)
            .issuer("myworld-api")
            .issueTime(Date.from(now))
            .expirationTime(Date.from(exp))
            .jwtID(UUID.randomUUID().toString())
            .build()

        val signed = SignedJWT(JWSHeader(JWSAlgorithm.HS256), claims)
        signed.sign(MACSigner(signingKeyBytes))
        return signed.serialize()
    }

    fun parseAndVerify(token: String): AuthenticatedUser {
        return try {
            val signed = SignedJWT.parse(token)
            if (!signed.verify(MACVerifier(signingKeyBytes))) {
                throw UnauthorizedException("INVALID_TOKEN", "Invalid access token signature")
            }
            val claims = signed.jwtClaimsSet
            val exp = claims.expirationTime?.toInstant()
                ?: throw UnauthorizedException("INVALID_TOKEN", "Access token missing expiration")
            if (!exp.isAfter(clock.instant())) {
                throw UnauthorizedException("TOKEN_EXPIRED", "Access token expired")
            }
            val userId = UUID.fromString(claims.subject)
            val email = claims.getStringClaim("email") ?: ""
            AuthenticatedUser(userId = userId, email = email)
        } catch (ex: UnauthorizedException) {
            throw ex
        } catch (_: Exception) {
            throw UnauthorizedException("INVALID_TOKEN", "Malformed or invalid access token")
        }
    }
}

object TokenCrypto {
    private val random = SecureRandom()

    fun generateOpaqueToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
