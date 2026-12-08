package com.myworld.feature.games

import com.myworld.core.model.GameBoardSnapshot
import com.myworld.core.model.GameSession
import com.myworld.core.model.GameType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameViewHelperTest {

    @Test
    fun `algebraic square maps row and col correctly`() {
        assertEquals("a8", GameViewHelper.algebraicSquare(0, 0))
        assertEquals("h1", GameViewHelper.algebraicSquare(7, 7))
        assertEquals("e4", GameViewHelper.algebraicSquare(4, 4))
    }

    @Test
    fun `ludo token eligibility checks yard-6 and exact home finish`() {
        assertFalse(GameViewHelper.canLudoTokenMove(-1, 4))
        assertTrue(GameViewHelper.canLudoTokenMove(-1, 6))
        assertTrue(GameViewHelper.canLudoTokenMove(54, 2))
        assertFalse(GameViewHelper.canLudoTokenMove(54, 3))
        assertFalse(GameViewHelper.canLudoTokenMove(56, 1))
    }

    @Test
    fun `seatForUser resolves player one and two reliably`() {
        val session = GameSession(
            id = "g1",
            coupleId = "c1",
            gameType = GameType.CHESS,
            status = "ACTIVE",
            stateVersion = 1L,
            currentTurnUserId = "u1",
            playerOneId = "u1",
            playerTwoId = "u2",
            boardStateJson = "{}",
            board = GameBoardSnapshot.Chess(emptyList(), true, "KQkq", null, false, null),
            winnerUserId = null,
            moveCount = 0,
            endedReason = null,
            finishedAtIso = null,
            createdAtIso = "2026-12-08T00:00:00Z",
            updatedAtIso = "2026-12-08T00:00:00Z",
        )
        assertEquals(1, GameViewHelper.seatForUser(session, "u1"))
        assertEquals(2, GameViewHelper.seatForUser(session, "u2"))
    }
}
