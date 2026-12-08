package com.myworld.games

import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.shared.BadRequestException

class SnakesLaddersEngine(
    private val objectMapper: ObjectMapper,
    private val rollDie: () -> Int,
) {
    fun initialStateJson(): String = objectMapper.writeValueAsString(SnakesLaddersBoardState())

    fun applyMove(stateJson: String, seat: Int, input: GameMoveInput): EngineStepResult {
        val state = objectMapper.readValue(stateJson, SnakesLaddersBoardState::class.java)
        if (seat != state.turnSeat) {
            throw BadRequestException("NOT_YOUR_TURN", "It is not your turn")
        }
        if (input.action != null && input.action.uppercase() != "ROLL") {
            throw BadRequestException("INVALID_MOVE", "Unsupported action for Snakes & Ladders")
        }

        val roll = rollDie().coerceIn(1, 6)
        val currentPos = if (seat == 1) state.playerOnePos else state.playerTwoPos
        val candidatePos = currentPos + roll

        var finalPos = currentPos
        val event: String
        var bonusTurn = false

        when {
            candidatePos > 100 -> {
                event = "P$seat rolled $roll — needs exact ${100 - currentPos} to reach 100!"
            }
            candidatePos == 100 -> {
                finalPos = 100
                event = "P$seat rolled $roll and reached 100!"
            }
            else -> {
                val ladder = LADDERS[candidatePos]
                val snake = SNAKES[candidatePos]
                finalPos = ladder ?: snake ?: candidatePos
                bonusTurn = roll == 6
                event = buildString {
                    append("P$seat rolled $roll -> $candidatePos")
                    if (ladder != null) append(" • Ladder up to $ladder!")
                    if (snake != null) append(" • Snake down to $snake!")
                    if (bonusTurn) append(" • Bonus turn!")
                }
            }
        }

        val nextP1 = if (seat == 1) finalPos else state.playerOnePos
        val nextP2 = if (seat == 2) finalPos else state.playerTwoPos
        val nextSeat = if (finalPos == 100 || !bonusTurn) (if (seat == 1) 2 else 1) else seat
        val outcome = when {
            nextP1 == 100 -> GameOutcome.PLAYER_ONE_WIN
            nextP2 == 100 -> GameOutcome.PLAYER_TWO_WIN
            else -> GameOutcome.IN_PROGRESS
        }
        val reason = if (outcome != GameOutcome.IN_PROGRESS) "REACHED_100" else null

        val nextState = SnakesLaddersBoardState(
            playerOnePos = nextP1,
            playerTwoPos = nextP2,
            turnSeat = nextSeat,
            lastRoll = roll,
            lastEvent = event,
        )
        return EngineStepResult(
            nextStateJson = objectMapper.writeValueAsString(nextState),
            nextTurnSeat = nextSeat,
            outcome = outcome,
            endedReason = reason,
            summary = event,
        )
    }

    companion object {
        val LADDERS: Map<Int, Int> = mapOf(
            4 to 14, 9 to 31, 20 to 38, 28 to 84,
            40 to 59, 51 to 67, 63 to 81, 71 to 91,
        )
        val SNAKES: Map<Int, Int> = mapOf(
            17 to 7, 54 to 34, 62 to 19, 64 to 60,
            87 to 24, 93 to 73, 95 to 75, 99 to 78,
        )
    }
}
