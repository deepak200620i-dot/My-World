package com.myworld.games

import com.myworld.shared.AuthenticatedUser
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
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

data class CreateGameSessionRequest(
    @field:NotBlank
    val gameType: String,
)

data class SubmitGameMoveRequest(
    @field:NotNull
    val expectedStateVersion: Long,
    @field:NotNull
    val moveIdempotencyKey: UUID,
    val action: String? = null,
    val from: String? = null,
    val to: String? = null,
    val promotion: String? = null,
    val tokenIndex: Int? = null,
)

data class WsGameMoveMessage(
    val sessionId: UUID,
    val expectedStateVersion: Long,
    val moveIdempotencyKey: UUID,
    val action: String? = null,
    val from: String? = null,
    val to: String? = null,
    val promotion: String? = null,
    val tokenIndex: Int? = null,
)

@RestController
@RequestMapping("/api/v1/couples/{coupleId}/games")
class GameController(
    private val gameService: GameService,
) {
    @GetMapping
    fun listSessions(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
    ): List<GameSessionDto> = gameService.listSessions(principal.userId, coupleId)

    @PostMapping
    fun createSession(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @Valid @RequestBody request: CreateGameSessionRequest,
    ): GameSessionDto = gameService.createSession(principal.userId, coupleId, request.gameType)

    @GetMapping("/{sessionId}")
    fun getSession(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable sessionId: UUID,
    ): GameSessionDto = gameService.getSession(principal.userId, coupleId, sessionId)

    @PostMapping("/{sessionId}/moves")
    fun submitMove(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable sessionId: UUID,
        @Valid @RequestBody request: SubmitGameMoveRequest,
    ): GameSessionDto = gameService.submitMove(
        userId = principal.userId,
        coupleId = coupleId,
        sessionId = sessionId,
        expectedStateVersion = request.expectedStateVersion,
        moveIdempotencyKey = request.moveIdempotencyKey,
        moveInput = GameMoveInput(
            action = request.action,
            from = request.from,
            to = request.to,
            promotion = request.promotion,
            tokenIndex = request.tokenIndex,
        ),
    )

    @PostMapping("/{sessionId}/forfeit")
    fun forfeitSession(
        @AuthenticationPrincipal principal: AuthenticatedUser,
        @PathVariable coupleId: UUID,
        @PathVariable sessionId: UUID,
    ): GameSessionDto = gameService.forfeitSession(principal.userId, coupleId, sessionId)
}

@Controller
class GameWebSocketController(
    private val gameService: GameService,
) {
    @MessageMapping("/couples.{coupleId}.game.move")
    fun onMove(
        @DestinationVariable coupleId: UUID,
        message: WsGameMoveMessage,
        principal: Principal?,
    ) {
        val authUser = (principal as? UsernamePasswordAuthenticationToken)?.principal as? AuthenticatedUser
            ?: return
        runCatching {
            gameService.submitMove(
                userId = authUser.userId,
                coupleId = coupleId,
                sessionId = message.sessionId,
                expectedStateVersion = message.expectedStateVersion,
                moveIdempotencyKey = message.moveIdempotencyKey,
                moveInput = GameMoveInput(
                    action = message.action,
                    from = message.from,
                    to = message.to,
                    promotion = message.promotion,
                    tokenIndex = message.tokenIndex,
                ),
            )
        }
    }
}
