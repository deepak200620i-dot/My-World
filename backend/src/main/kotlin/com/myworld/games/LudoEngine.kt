package com.myworld.games

import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.shared.BadRequestException

class LudoEngine(
    private val objectMapper: ObjectMapper,
    private val rollDie: () -> Int,
) {
    fun initialStateJson(): String = objectMapper.writeValueAsString(LudoBoardState())

    fun applyMove(stateJson: String, seat: Int, input: GameMoveInput): EngineStepResult {
        val state = objectMapper.readValue(stateJson, LudoBoardState::class.java)
        if (seat != state.turnSeat) {
            throw BadRequestException("NOT_YOUR_TURN", "It is not your turn")
        }

        val action = (input.action ?: if (state.phase == "ROLL") "ROLL" else "MOVE").uppercase()
        return when (action) {
            "ROLL" -> handleRoll(state, seat)
            "MOVE" -> handleMove(state, seat, input.tokenIndex)
            else -> throw BadRequestException("INVALID_MOVE", "Ludo action must be ROLL or MOVE")
        }
    }

    private fun handleRoll(state: LudoBoardState, seat: Int): EngineStepResult {
        if (state.phase != "ROLL") {
            throw BadRequestException("INVALID_PHASE", "Select a token to move for roll ${state.currentRoll}")
        }
        val roll = rollDie().coerceIn(1, 6)
        val tokens = if (seat == 1) state.p1Tokens else state.p2Tokens
        val nextSixes = if (roll == 6) state.consecutiveSixes + 1 else 0

        if (nextSixes >= 3) {
            val nextSeat = otherSeat(seat)
            val msg = "P$seat rolled three 6s in a row — turn passes!"
            return EngineStepResult(
                nextStateJson = objectMapper.writeValueAsString(
                    state.copy(
                        turnSeat = nextSeat,
                        phase = "ROLL",
                        currentRoll = roll,
                        consecutiveSixes = 0,
                        lastEvent = msg,
                    ),
                ),
                nextTurnSeat = nextSeat,
                outcome = GameOutcome.IN_PROGRESS,
                summary = msg,
            )
        }

        val legalIndices = legalTokenIndices(tokens, roll)
        if (legalIndices.isEmpty()) {
            val nextSeat = otherSeat(seat)
            val msg = "P$seat rolled $roll — no legal token moves"
            return EngineStepResult(
                nextStateJson = objectMapper.writeValueAsString(
                    state.copy(
                        turnSeat = nextSeat,
                        phase = "ROLL",
                        currentRoll = roll,
                        consecutiveSixes = 0,
                        lastEvent = msg,
                    ),
                ),
                nextTurnSeat = nextSeat,
                outcome = GameOutcome.IN_PROGRESS,
                summary = msg,
            )
        }

        val msg = "P$seat rolled $roll — select a token"
        return EngineStepResult(
            nextStateJson = objectMapper.writeValueAsString(
                state.copy(
                    phase = "MOVE",
                    currentRoll = roll,
                    consecutiveSixes = nextSixes,
                    lastEvent = msg,
                ),
            ),
            nextTurnSeat = seat,
            outcome = GameOutcome.IN_PROGRESS,
            summary = msg,
        )
    }

    private fun handleMove(state: LudoBoardState, seat: Int, tokenIndex: Int?): EngineStepResult {
        if (state.phase != "MOVE" || state.currentRoll == null) {
            throw BadRequestException("INVALID_PHASE", "Roll the die first")
        }
        val idx = tokenIndex ?: throw BadRequestException("INVALID_MOVE", "tokenIndex is required")
        if (idx !in 0..3) {
            throw BadRequestException("INVALID_MOVE", "tokenIndex must be 0..3")
        }
        val roll = state.currentRoll
        val myTokens = (if (seat == 1) state.p1Tokens else state.p2Tokens).toMutableList()
        val oppTokens = (if (seat == 1) state.p2Tokens else state.p1Tokens).toMutableList()
        val cur = myTokens[idx]
        if (!canTokenMove(cur, roll)) {
            throw BadRequestException("ILLEGAL_MOVE", "Token ${idx + 1} cannot move on roll $roll")
        }

        val nextStep = if (cur == -1) 0 else cur + roll
        myTokens[idx] = nextStep

        var captured = false
        if (nextStep in 0..50) {
            val myGlobal = toGlobalRingIndex(seat, nextStep)
            if (myGlobal !in SAFE_GLOBAL_CELLS) {
                for (oi in 0..3) {
                    val oStep = oppTokens[oi]
                    if (oStep in 0..50 && toGlobalRingIndex(otherSeat(seat), oStep) == myGlobal) {
                        oppTokens[oi] = -1
                        captured = true
                    }
                }
            }
        }

        val allHome = myTokens.all { it == HOME_STEP }
        val reachedHomeNow = nextStep == HOME_STEP
        val bonusTurn = !allHome && (roll == 6 || captured || reachedHomeNow)
        val nextSeat = if (bonusTurn) seat else otherSeat(seat)

        val msg = buildString {
            append("P$seat moved token ${idx + 1} ")
            if (cur == -1) append("out of yard") else append("to step $nextStep")
            if (captured) append(" • Captured opponent token!")
            if (reachedHomeNow) append(" • Home!")
            if (bonusTurn) append(" • Bonus roll!")
        }

        val nextP1 = if (seat == 1) myTokens else oppTokens
        val nextP2 = if (seat == 2) myTokens else oppTokens
        val outcome = when {
            allHome && seat == 1 -> GameOutcome.PLAYER_ONE_WIN
            allHome && seat == 2 -> GameOutcome.PLAYER_TWO_WIN
            else -> GameOutcome.IN_PROGRESS
        }
        val reason = if (outcome != GameOutcome.IN_PROGRESS) "ALL_TOKENS_HOME" else null

        return EngineStepResult(
            nextStateJson = objectMapper.writeValueAsString(
                LudoBoardState(
                    p1Tokens = nextP1,
                    p2Tokens = nextP2,
                    turnSeat = nextSeat,
                    phase = "ROLL",
                    currentRoll = roll,
                    consecutiveSixes = if (roll == 6 && bonusTurn) state.consecutiveSixes else 0,
                    lastEvent = msg,
                ),
            ),
            nextTurnSeat = nextSeat,
            outcome = outcome,
            endedReason = reason,
            summary = msg,
        )
    }

    private fun legalTokenIndices(tokens: List<Int>, roll: Int): List<Int> =
        tokens.indices.filter { canTokenMove(tokens[it], roll) }

    private fun canTokenMove(step: Int, roll: Int): Boolean = when {
        step == HOME_STEP -> false
        step == -1 -> roll == 6
        else -> step + roll <= HOME_STEP
    }

    private fun otherSeat(seat: Int): Int = if (seat == 1) 2 else 1

    companion object {
        const val HOME_STEP = 56
        val SAFE_GLOBAL_CELLS: Set<Int> = setOf(0, 8, 13, 21, 26, 34, 39, 47)

        fun toGlobalRingIndex(seat: Int, step: Int): Int {
            val offset = if (seat == 1) 0 else 26
            return (offset + step) % 52
        }
    }
}
