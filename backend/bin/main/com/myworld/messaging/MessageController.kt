package com.myworld.messaging

import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.RateLimiter
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.ResponseEntity
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class SendMessageRequest(
    @field:NotNull
    val clientMessageId: UUID,
    val messageType: String = "TEXT",
    @field:Size(max = 4000)
    val body: String? = null,
    val replyToMessageId: UUID? = null,
    val mediaObjectId: UUID? = null,
    val stickerId: String? = null,
)

data class AckMessagesRequest(
    val messageIds: List<UUID> = emptyList(),
)

@RestController
@RequestMapping("/api/v1/couples/{coupleId}/messages")
class MessageController(
    private val messageService: MessageService,
    private val rateLimiter: RateLimiter,
) {

    @PostMapping
    fun sendMessage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: SendMessageRequest,
    ): ChatMessageDto {
        rateLimiter.checkAllowed(key = "msg:send:${principal.userId}", maxRequests = 60, windowSeconds = 60)
        return messageService.sendMessage(
            userId = principal.userId,
            coupleId = coupleId,
            clientMessageId = request.clientMessageId,
            messageTypeRaw = request.messageType,
            rawBody = request.body,
            replyToMessageId = request.replyToMessageId,
            mediaObjectId = request.mediaObjectId,
            stickerId = request.stickerId,
        )
    }

    @GetMapping
    fun fetchMessages(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @RequestParam(required = false) afterSeq: Long?,
        @RequestParam(required = false) beforeSeq: Long?,
        @RequestParam(defaultValue = "40") limit: Int,
    ): MessageSyncPageDto {
        return if (afterSeq != null) {
            messageService.syncAfterSequence(principal.userId, coupleId, afterSeq, limit)
        } else {
            messageService.historyBeforeSequence(principal.userId, coupleId, beforeSeq, limit)
        }
    }

    @PostMapping("/ack-delivered")
    fun ackDelivered(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @RequestBody request: AckMessagesRequest,
    ): ResponseEntity<Void> {
        messageService.ackDelivered(principal.userId, coupleId, request.messageIds)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/ack-read")
    fun ackRead(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @RequestBody request: AckMessagesRequest,
    ): ResponseEntity<Void> {
        messageService.ackRead(principal.userId, coupleId, request.messageIds)
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/{messageId}")
    fun deleteMessage(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable messageId: UUID,
        @RequestParam(defaultValue = "SELF") scope: DeleteScope,
    ): ResponseEntity<Void> {
        messageService.deleteMessage(principal.userId, coupleId, messageId, scope)
        return ResponseEntity.noContent().build()
    }
}
