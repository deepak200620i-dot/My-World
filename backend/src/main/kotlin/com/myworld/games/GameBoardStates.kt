package com.myworld.games

enum class GameType {
    CHESS,
    CHECKERS,
    SNAKES_AND_LADDERS,
    LUDO,
}

enum class GameOutcome {
    IN_PROGRESS,
    PLAYER_ONE_WIN,
    PLAYER_TWO_WIN,
    DRAW,
}

data class EngineStepResult(
    val nextStateJson: String,
    val nextTurnSeat: Int,
    val outcome: GameOutcome,
    val endedReason: String? = null,
    val summary: String,
)

data class ChessBoardState(
    val rows: List<String>,
    val whiteTurn: Boolean = true,
    val castlingRights: String = "KQkq",
    val enPassantSquare: String? = null,
    val halfMoveClock: Int = 0,
    val fullMoveNumber: Int = 1,
    val inCheck: Boolean = false,
    val lastMove: String? = null,
)

data class CheckersBoardState(
    val rows: List<String>,
    val redTurn: Boolean = true,
    val forcedFrom: String? = null,
    val lastMove: String? = null,
)

data class SnakesLaddersBoardState(
    val playerOnePos: Int = 0,
    val playerTwoPos: Int = 0,
    val turnSeat: Int = 1,
    val lastRoll: Int? = null,
    val lastEvent: String? = "Roll the die to begin!",
)

data class LudoBoardState(
    val p1Tokens: List<Int> = listOf(-1, -1, -1, -1),
    val p2Tokens: List<Int> = listOf(-1, -1, -1, -1),
    val turnSeat: Int = 1,
    val phase: String = "ROLL",
    val currentRoll: Int? = null,
    val consecutiveSixes: Int = 0,
    val lastEvent: String? = "Roll the die to begin!",
)

data class GameMoveInput(
    val action: String? = null,
    val from: String? = null,
    val to: String? = null,
    val promotion: String? = null,
    val tokenIndex: Int? = null,
)
