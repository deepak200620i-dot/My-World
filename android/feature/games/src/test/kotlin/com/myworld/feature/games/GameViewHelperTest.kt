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

    @Test
    fun `ludoBoardCoordinates maps yards, opposite start cells, home stretch, and home cleanly`() {
        val p1Yard = listOf(1.5f to 1.5f, 4.5f to 1.5f, 1.5f to 4.5f, 4.5f to 4.5f)
        assertEquals(1.5f to 1.5f, GameViewHelper.ludoBoardCoordinates(1, 0, -1, p1Yard))

        val (p1StartX, p1StartY) = GameViewHelper.ludoBoardCoordinates(1, 0, 0, p1Yard)
        val (p2StartX, p2StartY) = GameViewHelper.ludoBoardCoordinates(2, 0, 0, p1Yard)
        assertTrue(p1StartX in 1f..2f && p1StartY in 6f..7f)
        assertTrue(p2StartX in 13f..14f && p2StartY in 8f..9f)

        val (p1StretchX, p1StretchY) = GameViewHelper.ludoBoardCoordinates(1, 1, 51, p1Yard)
        assertEquals(1.5f, p1StretchX)
        assertEquals(7.5f, p1StretchY)

        val (p2HomeX, p2HomeY) = GameViewHelper.ludoBoardCoordinates(2, 0, 56, p1Yard)
        assertTrue(p2HomeX > 7.5f && p2HomeY == 7.5f)
    }
}
