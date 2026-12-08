package com.myworld.games

import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.couple.CoupleAuthorizationService
import com.myworld.couple.CoupleMemberRepository
import com.myworld.couple.CoupleSpaceRepository
import com.myworld.identity.UserRepository
import com.myworld.notifications.NotificationService
import com.myworld.realtime.RealtimeEventPublisher
import com.myworld.shared.BadRequestException
import com.myworld.shared.ConflictException
import com.myworld.shared.NotFoundException
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.security.SecureRandom
import java.time.Clock
import java.util.UUID

interface DiceRoller {
    fun rollD6(): Int
}

@Component
class SecureDiceRoller : DiceRoller {
    private val rng = SecureRandom()
    override fun rollD6(): Int = rng.nextInt(6) + 1
}

@Service
class GameService(
    private val gameSessionRepository: GameSessionRepository,
    private val gameMoveRepository: GameMoveRepository,
    private val coupleSpaceRepository: CoupleSpaceRepository,
    private val coupleMemberRepository: CoupleMemberRepository,
    private val userRepository: UserRepository,
    private val coupleAuthorizationService: CoupleAuthorizationService,
    private val realtimeEventPublisher: RealtimeEventPublisher,
    private val notificationService: NotificationService,
    private val objectMapper: ObjectMapper,
    private val diceRoller: DiceRoller,
    private val clock: Clock,
) {
    private val chessEngine = ChessEngine(objectMapper)
    private val checkersEngine = CheckersEngine(objectMapper)
    private val snakesEngine = SnakesLaddersEngine(objectMapper) { diceRoller.rollD6() }
    private val ludoEngine = LudoEngine(objectMapper) { diceRoller.rollD6() }

    @Transactional(readOnly = true)
    fun listSessions(userId: UUID, coupleId: UUID): List<GameSessionDto> {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        return gameSessionRepository.findAllByCoupleIdOrderByUpdatedAtDesc(coupleId)
            .map { it.toDto(emptyList()) }
    }

    @Transactional(readOnly = true)
    fun getSession(userId: UUID, coupleId: UUID, sessionId: UUID): GameSessionDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = gameSessionRepository.findByIdAndCoupleId(sessionId, coupleId)
            ?: throw NotFoundException("GAME_NOT_FOUND", "Game session not found")
        val moves = gameMoveRepository.findTop30BySessionIdOrderBySequenceDesc(sessionId)
            .reversed()
            .map { it.toDto() }
        return session.toDto(moves)
    }

    @Transactional
    fun createSession(userId: UUID, coupleId: UUID, gameTypeRaw: String): GameSessionDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val space = coupleSpaceRepository.findById(coupleId).orElse(null)
            ?: throw NotFoundException("COUPLE_NOT_FOUND", "Couple space not found")
        if (space.status != "ACTIVE") {
            throw ConflictException("COUPLE_NOT_ACTIVE", "Games require an active linked couple space")
        }

        val partner = coupleMemberRepository
            .findAllByIdCoupleIdAndMembershipStatus(coupleId, "ACTIVE")
            .firstOrNull { it.id.userId != userId }
            ?: throw ConflictException("PARTNER_NOT_FOUND", "Games require both partners linked")

        val gameType = try {
            GameType.valueOf(gameTypeRaw.trim().uppercase())
        } catch (_: Exception) {
            throw BadRequestException("INVALID_GAME_TYPE", "Unsupported game type: $gameTypeRaw")
        }

        val initialBoardJson = when (gameType) {
            GameType.CHESS -> chessEngine.initialStateJson()
            GameType.CHECKERS -> checkersEngine.initialStateJson()
            GameType.SNAKES_AND_LADDERS -> snakesEngine.initialStateJson()
            GameType.LUDO -> ludoEngine.initialStateJson()
        }

        val now = clock.instant()
        val session = gameSessionRepository.save(
            GameSessionEntity(
                id = UUID.randomUUID(),
                coupleId = coupleId,
                gameType = gameType.name,
                status = "ACTIVE",
                stateVersion = 1L,
                currentTurnUserId = userId,
                playerOneId = userId,
                playerTwoId = partner.id.userId,
                boardStateJson = initialBoardJson,
                moveCount = 0,
                createdAt = now,
                updatedAt = now,
            ),
        )

        val dto = session.toDto(emptyList())
        broadcastGameUpdate(coupleId, dto)
        notifyPartner(userId, coupleId, partner.id.userId, gameType.name, "Started a new match!", session.id)
        return dto
    }

    @Transactional
    fun submitMove(
        userId: UUID,
        coupleId: UUID,
        sessionId: UUID,
        expectedStateVersion: Long,
        moveIdempotencyKey: UUID,
        moveInput: GameMoveInput,
    ): GameSessionDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = gameSessionRepository.findByIdAndCoupleIdForUpdate(sessionId, coupleId)
            ?: throw NotFoundException("GAME_NOT_FOUND", "Game session not found")

        // Idempotent replay handling: duplicate idempotencyKey returns current authoritative snapshot.
        val existingMove = gameMoveRepository.findBySessionIdAndPlayerIdAndMoveIdempotencyKey(
            sessionId,
            userId,
            moveIdempotencyKey,
        )
        if (existingMove != null) {
            val moves = gameMoveRepository.findTop30BySessionIdOrderBySequenceDesc(sessionId)
                .reversed()
                .map { it.toDto() }
            return session.toDto(moves)
        }

        if (session.status != "ACTIVE") {
            throw ConflictException("GAME_NOT_ACTIVE", "Game session is already ${session.status}")
        }
        if (session.stateVersion != expectedStateVersion) {
            throw ConflictException(
                "VERSION_CONFLICT",
                "Game state advanced to version ${session.stateVersion}",
            )
        }

        val seat = when (userId) {
            session.playerOneId -> 1
            session.playerTwoId -> 2
            else -> throw ConflictException("PLAYER_NOT_IN_GAME", "User is not seated in this game")
        }
        if (session.currentTurnUserId != userId) {
            throw ConflictException("NOT_YOUR_TURN", "Wait for your partner's move")
        }

        val gameType = GameType.valueOf(session.gameType)
        val stepResult = when (gameType) {
            GameType.CHESS -> chessEngine.applyMove(session.boardStateJson, seat, moveInput)
            GameType.CHECKERS -> checkersEngine.applyMove(session.boardStateJson, seat, moveInput)
            GameType.SNAKES_AND_LADDERS -> snakesEngine.applyMove(session.boardStateJson, seat, moveInput)
            GameType.LUDO -> ludoEngine.applyMove(session.boardStateJson, seat, moveInput)
        }

        val now = clock.instant()
        val nextSeq = session.moveCount.toLong() + 1L
        val storedPayload = objectMapper.writeValueAsString(
            mapOf(
                "action" to moveInput.action,
                "from" to moveInput.from,
                "to" to moveInput.to,
                "tokenIndex" to moveInput.tokenIndex,
                "summary" to stepResult.summary,
            ),
        )
        gameMoveRepository.save(
            GameMoveEntity(
                id = UUID.randomUUID(),
                sessionId = sessionId,
                sequence = nextSeq,
                playerId = userId,
                moveIdempotencyKey = moveIdempotencyKey,
                movePayloadJson = storedPayload,
                createdAt = now,
            ),
        )

        session.boardStateJson = stepResult.nextStateJson
        session.stateVersion += 1L
        session.moveCount += 1
        session.updatedAt = now

        when (stepResult.outcome) {
            GameOutcome.IN_PROGRESS -> {
                session.currentTurnUserId = if (stepResult.nextTurnSeat == 1) session.playerOneId else session.playerTwoId
            }
            GameOutcome.PLAYER_ONE_WIN -> {
                session.status = "COMPLETED"
                session.currentTurnUserId = null
                session.winnerUserId = session.playerOneId
                session.endedReason = stepResult.endedReason
                session.finishedAt = now
            }
            GameOutcome.PLAYER_TWO_WIN -> {
                session.status = "COMPLETED"
                session.currentTurnUserId = null
                session.winnerUserId = session.playerTwoId
                session.endedReason = stepResult.endedReason
                session.finishedAt = now
            }
            GameOutcome.DRAW -> {
                session.status = "DRAW"
                session.currentTurnUserId = null
                session.winnerUserId = null
                session.endedReason = stepResult.endedReason
                session.finishedAt = now
            }
        }

        val saved = gameSessionRepository.save(session)
        val moves = gameMoveRepository.findTop30BySessionIdOrderBySequenceDesc(sessionId)
            .reversed()
            .map { it.toDto() }
        val dto = saved.toDto(moves)
        broadcastGameUpdate(coupleId, dto)

        val partnerId = if (userId == saved.playerOneId) saved.playerTwoId else saved.playerOneId
        if (partnerId != null && saved.currentTurnUserId == partnerId) {
            notifyPartner(userId, coupleId, partnerId, gameType.name, stepResult.summary, sessionId)
        }
        return dto
    }

    @Transactional
    fun forfeitSession(userId: UUID, coupleId: UUID, sessionId: UUID): GameSessionDto {
        coupleAuthorizationService.requireActiveMember(userId, coupleId)
        val session = gameSessionRepository.findByIdAndCoupleIdForUpdate(sessionId, coupleId)
            ?: throw NotFoundException("GAME_NOT_FOUND", "Game session not found")
        if (session.status != "ACTIVE") {
            throw ConflictException("GAME_NOT_ACTIVE", "Cannot forfeit a finished game")
        }

        val winner = if (userId == session.playerOneId) session.playerTwoId else session.playerOneId
        val now = clock.instant()
        session.status = "FORFEITED"
        session.currentTurnUserId = null
        session.winnerUserId = winner
        session.endedReason = "FORFEIT"
        session.finishedAt = now
        session.stateVersion += 1L
        session.updatedAt = now

        val saved = gameSessionRepository.save(session)
        val moves = gameMoveRepository.findTop30BySessionIdOrderBySequenceDesc(sessionId)
            .reversed()
            .map { it.toDto() }
        val dto = saved.toDto(moves)
        broadcastGameUpdate(coupleId, dto)
        return dto
    }

    private fun broadcastGameUpdate(coupleId: UUID, dto: GameSessionDto) {
        realtimeEventPublisher.publishToCouple(
            coupleId = coupleId,
            eventType = "GAME_STATE_UPDATED",
            payload = dto,
        )
    }

    private fun notifyPartner(
        actorUserId: UUID,
        coupleId: UUID,
        partnerId: UUID,
        gameType: String,
        summary: String,
        sessionId: UUID,
    ) {
        val actorName = userRepository.findById(actorUserId).orElse(null)?.displayName ?: "Your partner"
        notificationService.notifyGameTurn(
            recipientUserId = partnerId,
            coupleId = coupleId,
            actorDisplayName = actorName,
            gameType = gameType,
            summary = summary,
            sessionId = sessionId,
        )
    }

    private fun GameMoveEntity.toDto(): GameMoveDto {
        val summary = runCatching {
            val tree = objectMapper.readTree(movePayloadJson)
            tree.get("summary")?.asText()
        }.getOrNull() ?: "Move #$sequence"
        return GameMoveDto(
            id = id,
            sequence = sequence,
            playerId = playerId,
            moveIdempotencyKey = moveIdempotencyKey,
            summary = summary,
            createdAt = createdAt,
        )
    }

    private fun GameSessionEntity.toDto(recentMoves: List<GameMoveDto>): GameSessionDto = GameSessionDto(
        id = id,
        coupleId = coupleId,
        gameType = gameType,
        status = status,
        stateVersion = stateVersion,
        currentTurnUserId = currentTurnUserId,
        playerOneId = playerOneId,
        playerTwoId = playerTwoId,
        boardStateJson = boardStateJson,
        winnerUserId = winnerUserId,
        moveCount = moveCount,
        endedReason = endedReason,
        finishedAt = finishedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        recentMoves = recentMoves,
    )
}
