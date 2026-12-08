package com.myworld.core.model

enum class GameType(val displayTitle: String, val subtitle: String) {
    LUDO("Ludo", "Roll dice, unlock safe stars, race all 4 tokens home"),
    CHESS("Chess", "Classic 8x8 strategy with castling, en passant & checkmate"),
    SNAKES_AND_LADDERS("Snakes & Ladders", "Climb ladders, dodge snakes, exact roll to 100"),
    CHECKERS("Checkers", "Diagonal captures, mandatory jumps & king crowning"),
}

sealed interface GameBoardSnapshot {
    data class Chess(
        val rows: List<String>,
        val whiteTurn: Boolean,
        val castlingRights: String,
        val enPassantSquare: String?,
        val inCheck: Boolean,
        val lastMove: String?,
    ) : GameBoardSnapshot

    data class Checkers(
        val rows: List<String>,
        val redTurn: Boolean,
        val forcedFrom: String?,
        val lastMove: String?,
    ) : GameBoardSnapshot

    data class SnakesLadders(
        val playerOnePos: Int,
        val playerTwoPos: Int,
        val turnSeat: Int,
        val lastRoll: Int?,
        val lastEvent: String?,
    ) : GameBoardSnapshot

    data class Ludo(
        val p1Tokens: List<Int>,
        val p2Tokens: List<Int>,
        val turnSeat: Int,
        val phase: String,
        val currentRoll: Int?,
        val lastEvent: String?,
    ) : GameBoardSnapshot
}

data class GameMoveRecord(
    val id: String,
    val sequence: Long,
    val playerId: String,
    val moveIdempotencyKey: String,
    val summary: String,
    val createdAtIso: String,
)

data class GameSession(
    val id: String,
    val coupleId: String,
    val gameType: GameType,
    val status: String,
    val stateVersion: Long,
    val currentTurnUserId: String?,
    val playerOneId: String?,
    val playerTwoId: String?,
    val boardStateJson: String,
    val board: GameBoardSnapshot?,
    val winnerUserId: String?,
    val moveCount: Int,
    val endedReason: String?,
    val finishedAtIso: String?,
    val createdAtIso: String,
    val updatedAtIso: String,
    val recentMoves: List<GameMoveRecord> = emptyList(),
)

data class GameMoveCommand(
    val action: String? = null,
    val from: String? = null,
    val to: String? = null,
    val promotion: String? = null,
    val tokenIndex: Int? = null,
)
