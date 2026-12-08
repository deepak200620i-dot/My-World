package com.myworld.calling

import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.RateLimiter
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.http.ResponseEntity
import org.springframework.messaging.handler.annotation.DestinationVariable
import org.springframework.messaging.handler.annotation.MessageMapping
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.security.Principal
import java.util.UUID

data class StartCallRequest(
    @field:NotBlank
    val callType: String = "AUDIO",
)

data class EndCallRequest(
    val reason: String? = null,
)

data class RelayCallSignalRequest(
    @field:NotBlank
    val signalType: String,
    val payload: String? = null,
)

data class WsCallSignalMessage(
    val callId: UUID,
    val signalType: String,
    val payload: String? = null,
)

@RestController
@RequestMapping("/api/v1/couples/{coupleId}/calls")
class CallController(
    private val callService: CallService,
    private val rateLimiter: RateLimiter,
) {

    @PostMapping
    fun startCall(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: StartCallRequest,
    ): CallSessionJoinResponse {
        rateLimiter.checkAllowed(key = "call:start:${principal.userId}", maxRequests = 15, windowSeconds = 300)
        return callService.startCall(principal.userId, coupleId, request.callType)
    }

    @GetMapping("/active")
    fun getActiveCall(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): ResponseEntity<CallSessionJoinResponse> {
        val active = callService.getActiveCall(principal.userId, coupleId)
            ?: return ResponseEntity.noContent().build()
        return ResponseEntity.ok(active)
    }

    @PostMapping("/{callId}/answer")
    fun answerCall(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable callId: UUID,
    ): CallSessionJoinResponse = callService.answerCall(principal.userId, coupleId, callId)

    @PostMapping("/{callId}/reject")
    fun rejectCall(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable callId: UUID,
    ): CallSessionDto = callService.rejectCall(principal.userId, coupleId, callId)

    @PostMapping("/{callId}/end")
    fun endCall(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable callId: UUID,
        @RequestBody(required = false) request: EndCallRequest?,
    ): CallSessionDto = callService.endCall(principal.userId, coupleId, callId, request?.reason)

    @PostMapping("/{callId}/signal")
    fun relaySignal(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable callId: UUID,
        @Valid @RequestBody request: RelayCallSignalRequest,
    ): ResponseEntity<Void> {
        callService.relaySignal(principal.userId, coupleId, callId, request.signalType, request.payload)
        return ResponseEntity.noContent().build()
    }
}

@Controller
class CallSignalWebSocketController(
    private val callService: CallService,
) {
    @MessageMapping("/couples.{coupleId}.call.signal")
    fun onSignal(
        @DestinationVariable coupleId: UUID,
        message: WsCallSignalMessage,
        principal: Principal?,
    ) {
        val authUser = (principal as? UsernamePasswordAuthenticationToken)?.principal as? AuthenticatedUser
            ?: return
        callService.relaySignal(
            userId = authUser.userId,
            coupleId = coupleId,
            callId = message.callId,
            signalTypeRaw = message.signalType,
            payload = message.payload,
        )
    }
}
