package com.myworld.notifications

import com.myworld.shared.AuthenticatedUser
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

data class RegisterFcmTokenRequest(
    @field:NotBlank
    val fcmToken: String,
)

data class UpdateNotificationPreferenceRequest(
    @field:NotBlank
    val category: String,
    val enabled: Boolean,
    val previewMode: String = "GENERIC",
    val quietHoursStart: String? = null,
    val quietHoursEnd: String? = null,
)

@RestController
@RequestMapping("/api/v1")
class NotificationController(
    private val notificationService: NotificationService,
) {

    @PutMapping("/devices/fcm-token")
    fun registerToken(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: RegisterFcmTokenRequest,
    ): ResponseEntity<Void> {
        notificationService.registerToken(principal.userId, request.fcmToken)
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/devices/fcm-token")
    fun revokeToken(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @RequestParam fcmToken: String,
    ): ResponseEntity<Void> {
        notificationService.revokeToken(principal.userId, fcmToken)
        return ResponseEntity.noContent().build()
    }

    @GetMapping("/notifications/preferences")
    fun getPreferences(
        @AuthenticationPrincipal principal: AuthenticatedUser,
    ): List<NotificationPreferenceDto> = notificationService.getPreferences(principal.userId)

    @PutMapping("/notifications/preferences")
    fun updatePreference(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: UpdateNotificationPreferenceRequest,
    ): NotificationPreferenceDto = notificationService.updatePreference(
        userId = principal.userId,
        categoryRaw = request.category,
        enabled = request.enabled,
        previewModeRaw = request.previewMode,
        quietStart = request.quietHoursStart,
        quietEnd = request.quietHoursEnd,
    )
}
