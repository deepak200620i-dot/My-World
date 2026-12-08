package com.myworld.games

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.LockModeType
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "game_sessions")
class GameSessionEntity(
    @Id
    val id: UUID,
    @Column(name = "couple_id", nullable = false)
    val coupleId: UUID,
    @Column(name = "game_type", nullable = false, length = 32)
    val gameType: String,
    @Column(nullable = false, length = 24)
    var status: String = "ACTIVE",
    @Column(name = "state_version", nullable = false)
    var stateVersion: Long = 1L,
    @Column(name = "current_turn_user_id")
    var currentTurnUserId: UUID? = null,
    @Column(name = "player_one_id")
    val playerOneId: UUID? = null,
    @Column(name = "player_two_id")
    val playerTwoId: UUID? = null,
    @Column(name = "board_state_json", nullable = false, columnDefinition = "TEXT")
    var boardStateJson: String,
    @Column(name = "winner_user_id")
    var winnerUserId: UUID? = null,
    @Column(name = "move_count", nullable = false)
    var moveCount: Int = 0,
    @Column(name = "ended_reason", length = 48)
    var endedReason: String? = null,
    @Column(name = "finished_at")
    var finishedAt: Instant? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
    @Column(name = "updated_at", nullable = false)
    var updatedAt: Instant = Instant.now(),
)

@Entity
@Table(name = "game_moves")
class GameMoveEntity(
    @Id
    val id: UUID,
    @Column(name = "session_id", nullable = false)
    val sessionId: UUID,
    @Column(nullable = false)
    val sequence: Long,
    @Column(name = "player_id", nullable = false)
    val playerId: UUID,
    @Column(name = "move_idempotency_key", nullable = false)
    val moveIdempotencyKey: UUID,
    @Column(name = "move_payload_json", nullable = false, columnDefinition = "TEXT")
    val movePayloadJson: String,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
)

interface GameSessionRepository : JpaRepository<GameSessionEntity, UUID> {
    fun findAllByCoupleIdOrderByUpdatedAtDesc(coupleId: UUID): List<GameSessionEntity>
    fun findByIdAndCoupleId(id: UUID, coupleId: UUID): GameSessionEntity?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT g FROM GameSessionEntity g WHERE g.id = :id AND g.coupleId = :coupleId")
    fun findByIdAndCoupleIdForUpdate(id: UUID, coupleId: UUID): GameSessionEntity?
}

interface GameMoveRepository : JpaRepository<GameMoveEntity, UUID> {
    fun findBySessionIdAndPlayerIdAndMoveIdempotencyKey(
        sessionId: UUID,
        playerId: UUID,
        moveIdempotencyKey: UUID,
    ): GameMoveEntity?

    fun findTop30BySessionIdOrderBySequenceDesc(sessionId: UUID): List<GameMoveEntity>
}

data class GameMoveDto(
    val id: UUID,
    val sequence: Long,
    val playerId: UUID,
    val moveIdempotencyKey: UUID,
    val summary: String,
    val createdAt: Instant,
)

data class GameSessionDto(
    val id: UUID,
    val coupleId: UUID,
    val gameType: String,
    val status: String,
    val stateVersion: Long,
    val currentTurnUserId: UUID?,
    val playerOneId: UUID?,
    val playerTwoId: UUID?,
    val boardStateJson: String,
    val winnerUserId: UUID?,
    val moveCount: Int,
    val endedReason: String?,
    val finishedAt: Instant?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val recentMoves: List<GameMoveDto> = emptyList(),
)
