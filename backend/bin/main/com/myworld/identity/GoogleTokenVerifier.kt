package com.myworld.identity

import com.myworld.config.AppAuthProperties
import com.myworld.shared.UnauthorizedException
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.stereotype.Service

data class VerifiedGoogleUser(
    val subject: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String?,
)

interface GoogleTokenVerifier {
    fun verify(idToken: String): VerifiedGoogleUser
}

@Service
class NimbusGoogleTokenVerifier(
    private val props: AppAuthProperties,
) : GoogleTokenVerifier {

    private val decoder: JwtDecoder by lazy {
        NimbusJwtDecoder
            .withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs")
            .build()
    }

    override fun verify(idToken: String): VerifiedGoogleUser {
        if (props.googleClientIds.isEmpty()) {
            throw UnauthorizedException(
                code = "GOOGLE_AUTH_NOT_CONFIGURED",
                message = "Google authentication is not configured on the server",
            )
        }
        val jwt = try {
            decoder.decode(idToken)
        } catch (_: Exception) {
            throw UnauthorizedException("INVALID_GOOGLE_TOKEN", "Invalid Google ID token")
        }

        val issuer = jwt.issuer?.toString()
        if (issuer != "https://accounts.google.com" && issuer != "accounts.google.com") {
            throw UnauthorizedException("INVALID_GOOGLE_TOKEN", "Untrusted token issuer")
        }

        val audiences = jwt.audience ?: emptyList()
        if (audiences.none { it in props.googleClientIds }) {
            throw UnauthorizedException("INVALID_GOOGLE_TOKEN", "Token audience mismatch")
        }

        val emailVerified = jwt.getClaim<Boolean>("email_verified") == true
        val email = jwt.getClaimAsString("email")
        if (!emailVerified || email.isNullOrBlank()) {
            throw UnauthorizedException("EMAIL_NOT_VERIFIED", "Verified Google email is required")
        }

        val displayName = jwt.getClaimAsString("name")?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@")
        val avatarUrl = jwt.getClaimAsString("picture")

        return VerifiedGoogleUser(
            subject = jwt.subject,
            email = email,
            displayName = displayName.take(80),
            avatarUrl = avatarUrl,
        )
    }
}
