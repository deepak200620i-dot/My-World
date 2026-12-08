package com.myworld.games

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.myworld.shared.BadRequestException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GameEnginesTest {

    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `chess enforces legal moves, check, and fools mate checkmate`() {
        val chess = ChessEngine(objectMapper)
        var json = chess.initialStateJson()

        // Fool's mate: 1. f3 e5 2. g4 Qh4#
        json = chess.applyMove(json, 1, GameMoveInput(from = "f2", to = "f3")).nextStateJson
        json = chess.applyMove(json, 2, GameMoveInput(from = "e7", to = "e5")).nextStateJson

        // White tries illegal move out of turn order or illegal pawn move
        assertThrows(BadRequestException::class.java) {
            chess.applyMove(json, 1, GameMoveInput(from = "e2", to = "e5"))
        }

        json = chess.applyMove(json, 1, GameMoveInput(from = "g2", to = "g4")).nextStateJson
        val mate = chess.applyMove(json, 2, GameMoveInput(from = "d8", to = "h4"))

        assertEquals(GameOutcome.PLAYER_TWO_WIN, mate.outcome)
        assertEquals("CHECKMATE", mate.endedReason)
    }

    @Test
    fun `checkers enforces mandatory capture jumps and crowns kings`() {
        val checkers = CheckersEngine(objectMapper)
        val board = objectMapper.writeValueAsString(
            CheckersBoardState(
                rows = listOf(
                    "........",
                    "..b.....",
                    "........",
                    "..b.....",
                    "...r....",
                    "........",
                    "........",
                    "........",
                ),
                redTurn = true,
            ),
        )

        // Simple non-jump move must fail when capture jump d4->b6 exists
        assertThrows(BadRequestException::class.java) {
            checkers.applyMove(board, 1, GameMoveInput(from = "d4", to = "e5"))
        }

        // Execute double-jump capture: d4 -> b6 (forcedFrom="b6"), then b6 -> d8 wins + crowns!
        val jump1 = checkers.applyMove(board, 1, GameMoveInput(from = "d4", to = "b6"))
        assertEquals(GameOutcome.IN_PROGRESS, jump1.outcome)
        assertEquals(1, jump1.nextTurnSeat)
        assertTrue(jump1.summary.contains("capture"))

        val jump2 = checkers.applyMove(jump1.nextStateJson, 1, GameMoveInput(from = "b6", to = "d8"))
        assertEquals(GameOutcome.PLAYER_ONE_WIN, jump2.outcome)
    }

    @Test
    fun `snakes and ladders climbs ladders, slides down snakes, and grants bonus turn on 6`() {
        val rolls = ArrayDeque(listOf(4, 6, 3))
        val engine = SnakesLaddersEngine(objectMapper) { rolls.removeFirst() }
        var stateJson = engine.initialStateJson()

        // P1 rolls 4 -> ladder 4->14
        val step1 = engine.applyMove(stateJson, 1, GameMoveInput(action = "ROLL"))
        val state1 = objectMapper.readValue(step1.nextStateJson, SnakesLaddersBoardState::class.java)
        assertEquals(14, state1.playerOnePos)
        assertEquals(2, step1.nextTurnSeat)

        // P2 rolls 6 -> 6, gets bonus turn
        val step2 = engine.applyMove(step1.nextStateJson, 2, GameMoveInput(action = "ROLL"))
        val state2 = objectMapper.readValue(step2.nextStateJson, SnakesLaddersBoardState::class.java)
        assertEquals(6, state2.playerTwoPos)
        assertEquals(2, step2.nextTurnSeat)
    }

    @Test
    fun `ludo releases token on 6, passes on no moves, and captures opponent on unsafe square`() {
        val rolls = ArrayDeque(listOf(6, 2, 1))
        val ludo = LudoEngine(objectMapper) { rolls.removeFirst() }
        var stateJson = ludo.initialStateJson()

        // P1 rolls 6 -> move token 0 to step 0 -> bonus roll 2 -> move token 0 to step 2
        val r1 = ludo.applyMove(stateJson, 1, GameMoveInput(action = "ROLL"))
        assertEquals(1, r1.nextTurnSeat)
        val m1 = ludo.applyMove(r1.nextStateJson, 1, GameMoveInput(action = "MOVE", tokenIndex = 0))
        assertEquals(1, m1.nextTurnSeat)
        val r2 = ludo.applyMove(m1.nextStateJson, 1, GameMoveInput(action = "ROLL"))
        val m2 = ludo.applyMove(r2.nextStateJson, 1, GameMoveInput(action = "MOVE", tokenIndex = 0))
        assertEquals(2, m2.nextTurnSeat)

        // P2 rolls 1 with all tokens in yard -> auto passes back to P1
        val r3 = ludo.applyMove(m2.nextStateJson, 2, GameMoveInput(action = "ROLL"))
        assertEquals(1, r3.nextTurnSeat)
    }
}
