package com.myworld.identity

import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.RateLimiter
import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class GoogleSignInRequest(
    @field:NotBlank
    val idToken: String,
    @field:NotBlank
    @field:Size(max = 128)
    val deviceId: String,
)

data class RefreshTokenRequest(
    @field:NotBlank
    val refreshToken: String,
)

data class LogoutRequest(
    val refreshToken: String? = null,
)

data class UpdateProfileRequest(
    @field:NotBlank
    @field:Size(min = 1, max = 80)
    val displayName: String,
)

data class UpdatePrivacyRequest(
    val readReceiptsEnabled: Boolean? = null,
    val typingIndicatorsEnabled: Boolean? = null,
)

@RestController
@RequestMapping("/api/v1/auth")
class AuthController(
    private val authService: AuthService,
    private val rateLimiter: RateLimiter,
) {

    @PostMapping("/google")
    fun signInWithGoogle(
        @Valid @RequestBody request: GoogleSignInRequest,
        httpRequest: HttpServletRequest,
    ): AuthTokensResponse {
        val ip = httpRequest.remoteAddr ?: "unknown"
        rateLimiter.checkAllowed(key = "auth:google:$ip", maxRequests = 20, windowSeconds = 60)
        return authService.signInWithGoogle(request.idToken, request.deviceId)
    }

    @PostMapping("/refresh")
    fun refresh(
        @Valid @RequestBody request: RefreshTokenRequest,
        httpRequest: HttpServletRequest,
    ): AuthTokensResponse {
        val ip = httpRequest.remoteAddr ?: "unknown"
        rateLimiter.checkAllowed(key = "auth:refresh:$ip", maxRequests = 30, windowSeconds = 60)
        return authService.refresh(request.refreshToken)
    }

    @PostMapping("/logout")
    fun logout(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestBody(required = false) request: LogoutRequest?,
    ): ResponseEntity<Void> {
        authService.logout(principal.userId, request?.refreshToken)
        return ResponseEntity.noContent().build()
    }
}

@RestController
@RequestMapping("/api/v1/users")
class UserController(
    private val userService: UserService,
) {
    @GetMapping("/me")
    fun me(@AuthenticationPrincipal principal: AuthenticatedUser): UserProfileDto =
        userService.getMe(principal.userId)

    @PatchMapping("/me")
    fun updateProfile(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: UpdateProfileRequest,
    ): UserProfileDto = userService.updateDisplayName(principal.userId, request.displayName)

    @PatchMapping("/me/privacy")
    fun updatePrivacy(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestBody request: UpdatePrivacyRequest,
    ): PrivacySettingsDto = userService.updatePrivacy(
        principal.userId,
        request.readReceiptsEnabled,
        request.typingIndicatorsEnabled,
    )

    @DeleteMapping("/me")
    fun deleteAccount(@AuthenticationPrincipal principal: AuthenticatedUser): ResponseEntity<Void> {
        userService.deleteAccount(principal.userId)
        return ResponseEntity.noContent().build()
    }
}
