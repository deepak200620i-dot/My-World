package com.myworld.couple

import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.RateLimiter
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class JoinCoupleRequest(
    @field:NotBlank
    @field:Size(min = 8, max = 24)
    val inviteCode: String,
)

data class UnlinkCoupleRequest(
    val confirm: Boolean = false,
)

@RestController
@RequestMapping("/api/v1/couples")
class CoupleController(
    private val coupleService: CoupleService,
    private val rateLimiter: RateLimiter,
) {

    @PostMapping
    fun createCoupleSpace(
        @AuthenticationPrincipal principal: AuthenticatedUser,
    ): ResponseEntity<CoupleSpaceDto> {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(coupleService.createCoupleSpace(principal.userId))
    }

    @GetMapping("/current")
    fun getCurrentCouple(
        @AuthenticationPrincipal principal: AuthenticatedUser,
    ): CoupleSpaceDto = coupleService.getCurrentCouple(principal.userId)

    @GetMapping("/{coupleId}")
    fun getCouple(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): CoupleSpaceDto = coupleService.getCouple(principal.userId, coupleId)

    @PostMapping("/{coupleId}/invites")
    fun createInvite(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): ResponseEntity<CreatedInviteResponse> {
        rateLimiter.checkAllowed(key = "invite:create:${principal.userId}", maxRequests = 10, windowSeconds = 300)
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(coupleService.createInvite(principal.userId, coupleId))
    }

    @DeleteMapping("/{coupleId}/invites/{inviteId}")
    fun revokeInvite(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable inviteId: UUID,
    ): ResponseEntity<Void> {
        coupleService.revokeInvite(principal.userId, coupleId, inviteId)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/join")
    fun joinCouple(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @Valid @RequestBody request: JoinCoupleRequest,
    ): CoupleSpaceDto {
        rateLimiter.checkAllowed(key = "invite:join:${principal.userId}", maxRequests = 10, windowSeconds = 300)
        return coupleService.joinCouple(principal.userId, request.inviteCode)
    }

    @PostMapping("/{coupleId}/unlink")
    fun unlinkCouple(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @RequestBody request: UnlinkCoupleRequest,
    ): ResponseEntity<Void> {
        coupleService.unlinkCouple(principal.userId, coupleId, request.confirm)
        return ResponseEntity.noContent().build()
    }

    @PatchMapping("/{coupleId}/settings")
    fun updateSettings(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @RequestBody request: UpdateCoupleSettingsRequest,
    ): CoupleSpaceDto = coupleService.updateSettings(principal.userId, coupleId, request)
}
