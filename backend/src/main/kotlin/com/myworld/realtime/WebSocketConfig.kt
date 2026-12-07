package com.myworld.realtime

import com.myworld.couple.CoupleAuthorizationService
import com.myworld.identity.JwtService
import com.myworld.shared.AuthenticatedUser
import com.myworld.shared.ForbiddenException
import com.myworld.shared.RateLimiter
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.messaging.Message
import org.springframework.messaging.MessageChannel
import org.springframework.messaging.handler.annotation.DestinationVariable
import org.springframework.messaging.handler.annotation.MessageMapping
import org.springframework.messaging.simp.SimpMessagingTemplate
import org.springframework.messaging.simp.config.ChannelRegistration
import org.springframework.messaging.simp.config.MessageBrokerRegistry
import org.springframework.messaging.simp.stomp.StompCommand
import org.springframework.messaging.simp.stomp.StompHeaderAccessor
import org.springframework.messaging.support.ChannelInterceptor
import org.springframework.messaging.support.MessageHeaderAccessor
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.stereotype.Component
import org.springframework.stereotype.Controller
import org.springframework.stereotype.Service
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker
import org.springframework.web.socket.config.annotation.StompEndpointRegistry
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer
import java.security.Principal
import java.time.Instant
import java.util.UUID

data class RealtimeEnvelope(
    val type: String,
    val payload: Any,
    val emittedAt: Instant = Instant.now(),
)

@Service
class RealtimeEventPublisher(
    private val messagingTemplate: SimpMessagingTemplate,
) {
    fun publishToCouple(coupleId: UUID, eventType: String, payload: Any) {
        messagingTemplate.convertAndSend(
            "/topic/couples.$coupleId",
            RealtimeEnvelope(type = eventType, payload = payload),
        )
    }
}

@Component
class StompAuthChannelInterceptor(
    private val jwtService: JwtService,
    private val coupleAuthorizationService: CoupleAuthorizationService,
) : ChannelInterceptor {

    override fun preSend(message: Message<*>, channel: MessageChannel): Message<*> {
        val accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor::class.java)
            ?: return message

        when (accessor.command) {
            StompCommand.CONNECT -> {
                val rawHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION)
                    ?: accessor.getFirstNativeHeader("authorization")
                val token = rawHeader?.removePrefix("Bearer ")?.trim()
                if (!token.isNullOrBlank()) {
                    val user = jwtService.parseAndVerify(token)
                    accessor.user = UsernamePasswordAuthenticationToken(user, null, emptyList())
                } else if (accessor.user == null) {
                    throw ForbiddenException("WS_UNAUTHORIZED", "Missing WebSocket authentication")
                }
            }

            StompCommand.SUBSCRIBE -> {
                val destination = accessor.destination ?: ""
                if (destination.startsWith("/topic/couples.")) {
                    val principal = (accessor.user as? UsernamePasswordAuthenticationToken)
                        ?.principal as? AuthenticatedUser
                        ?: throw ForbiddenException("WS_UNAUTHORIZED", "Authentication required")
                    val coupleId = runCatching {
                        UUID.fromString(destination.removePrefix("/topic/couples."))
                    }.getOrNull() ?: throw ForbiddenException("INVALID_TOPIC", "Invalid couple topic")
                    coupleAuthorizationService.requireActiveMember(principal.userId, coupleId)
                }
            }

            else -> Unit
        }
        return message
    }
}

@Configuration
@EnableWebSocketMessageBroker
class WebSocketConfig(
    private val stompAuthChannelInterceptor: StompAuthChannelInterceptor,
) : WebSocketMessageBrokerConfigurer {

    override fun configureMessageBroker(registry: MessageBrokerRegistry) {
        registry.enableSimpleBroker("/topic", "/queue")
        registry.setApplicationDestinationPrefixes("/app")
    }

    override fun registerStompEndpoints(registry: StompEndpointRegistry) {
        registry.addEndpoint("/ws").setAllowedOriginPatterns("*")
    }

    override fun configureClientInboundChannel(registration: ChannelRegistration) {
        registration.interceptors(stompAuthChannelInterceptor)
    }
}

data class TypingPayload(
    val isTyping: Boolean,
)

data class TypingBroadcast(
    val userId: UUID,
    val isTyping: Boolean,
    val expiresAt: Instant,
)

@Controller
class TypingWebSocketController(
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val realtimeEventPublisher: RealtimeEventPublisher,
    private val rateLimiter: RateLimiter,
) {
    @MessageMapping("/couples.{coupleId}.typing")
    fun onTyping(
        @DestinationVariable coupleId: UUID,
        payload: TypingPayload,
        principal: Principal?,
    ) {
        val authUser = (principal as? UsernamePasswordAuthenticationToken)?.principal as? AuthenticatedUser
            ?: return
        coupleAuthorizationService.requireActiveMember(authUser.userId, coupleId)
        rateLimiter.checkAllowed("ws:typing:${authUser.userId}", maxRequests = 30, windowSeconds = 10)
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "TYPING_STATE",
            payload = TypingBroadcast(
                userId = authUser.userId,
                isTyping = payload.isTyping,
                expiresAt = Instant.now().plusSeconds(5),
            ),
        )
    }
}
