package com.myworld.games

import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.shared.BadRequestException
import kotlin.math.abs

class CheckersEngine(
    private val objectMapper: ObjectMapper,
) {
    fun initialStateJson(): String {
        val initial = CheckersBoardState(
            rows = listOf(
                ".b.b.b.b",
                "b.b.b.b.",
                ".b.b.b.b",
                "........",
                "........",
                "r.r.r.r.",
                ".r.r.r.r",
                "r.r.r.r.",
            ),
            redTurn = true,
        )
        return objectMapper.writeValueAsString(initial)
    }

    fun applyMove(stateJson: String, seat: Int, input: GameMoveInput): EngineStepResult {
        val state = objectMapper.readValue(stateJson, CheckersBoardState::class.java)
        val expectedSeat = if (state.redTurn) 1 else 2
        if (seat != expectedSeat) {
            throw BadRequestException("NOT_YOUR_TURN", "It is not your turn")
        }

        val fromRaw = input.from?.trim()?.lowercase()
            ?: throw BadRequestException("INVALID_MOVE", "Checkers move requires 'from' square")
        val toRaw = input.to?.trim()?.lowercase()
            ?: throw BadRequestException("INVALID_MOVE", "Checkers move requires 'to' square")
        val (fr, fc) = ChessEngine.parseSquare(fromRaw)
        val (tr, tc) = ChessEngine.parseSquare(toRaw)

        if (state.forcedFrom != null && state.forcedFrom != fromRaw) {
            throw BadRequestException("ILLEGAL_MOVE", "Must continue multi-jump with ${state.forcedFrom}")
        }

        val grid = state.rows.map { it.toCharArray() }.toTypedArray()
        val allJumps = generateAllJumps(grid, state.redTurn, state.forcedFrom)
        val legalMoves = if (allJumps.isNotEmpty()) {
            allJumps
        } else {
            generateSimpleMoves(grid, state.redTurn)
        }

        val chosen = legalMoves.firstOrNull { it.fr == fr && it.fc == fc && it.tr == tr && it.tc == tc }
            ?: throw BadRequestException(
                "ILLEGAL_MOVE",
                if (allJumps.isNotEmpty()) "Capture jump is mandatory" else "Illegal checkers move: $fromRaw -> $toRaw",
            )

        val piece = grid[fr][fc]
        grid[fr][fc] = '.'
        if (chosen.capturedR != null && chosen.capturedC != null) {
            grid[chosen.capturedR][chosen.capturedC] = '.'
        }

        val crowned = (state.redTurn && tr == 0 && piece == 'r') || (!state.redTurn && tr == 7 && piece == 'b')
        val placedPiece = when {
            state.redTurn && tr == 0 -> 'R'
            !state.redTurn && tr == 7 -> 'B'
            else -> piece
        }
        grid[tr][tc] = placedPiece

        val moreJumps = if (chosen.capturedR != null && !crowned) {
            generateJumpsForPiece(grid, tr, tc, state.redTurn)
        } else {
            emptyList()
        }

        val nextRedTurn = if (moreJumps.isNotEmpty()) state.redTurn else !state.redTurn
        val nextForcedFrom = if (moreJumps.isNotEmpty()) toRaw else null

        val oppHasPieces = countPieces(grid, !state.redTurn) > 0
        val oppMoves = if (nextRedTurn != state.redTurn && oppHasPieces) {
            generateAllJumps(grid, nextRedTurn, null).ifEmpty { generateSimpleMoves(grid, nextRedTurn) }
        } else {
            emptyList()
        }

        val (outcome, reason) = when {
            !oppHasPieces || (nextRedTurn != state.redTurn && oppMoves.isEmpty()) -> {
                (if (state.redTurn) GameOutcome.PLAYER_ONE_WIN else GameOutcome.PLAYER_TWO_WIN) to "NO_OPPONENT_MOVES"
            }
            else -> GameOutcome.IN_PROGRESS to null
        }

        val moveLabel = "$fromRaw→$toRaw${if (chosen.capturedR != null) " (capture)" else ""}"
        val nextState = CheckersBoardState(
            rows = grid.map { String(it) },
            redTurn = nextRedTurn,
            forcedFrom = nextForcedFrom,
            lastMove = moveLabel,
        )
        return EngineStepResult(
            nextStateJson = objectMapper.writeValueAsString(nextState),
            nextTurnSeat = if (nextRedTurn) 1 else 2,
            outcome = outcome,
            endedReason = reason,
            summary = "Checkers: $moveLabel",
        )
    }

    private data class Move(
        val fr: Int,
        val fc: Int,
        val tr: Int,
        val tc: Int,
        val capturedR: Int? = null,
        val capturedC: Int? = null,
    )

    private fun generateAllJumps(grid: Array<CharArray>, redTurn: Boolean, forcedFrom: String?): List<Move> {
        if (forcedFrom != null) {
            val (r, c) = ChessEngine.parseSquare(forcedFrom)
            return generateJumpsForPiece(grid, r, c, redTurn)
        }
        val out = mutableListOf<Move>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = grid[r][c]
                if (belongsToSide(p, redTurn)) {
                    out.addAll(generateJumpsForPiece(grid, r, c, redTurn))
                }
            }
        }
        return out
    }

    private fun generateJumpsForPiece(grid: Array<CharArray>, r: Int, c: Int, redTurn: Boolean): List<Move> {
        val p = grid[r][c]
        if (!belongsToSide(p, redTurn)) return emptyList()
        val out = mutableListOf<Move>()
        for (dr in allowedRowDirs(p, redTurn)) {
            for (dc in listOf(-1, 1)) {
                val mr = r + dr
                val mc = c + dc
                val tr = r + dr * 2
                val tc = c + dc * 2
                if (tr !in 0..7 || tc !in 0..7) continue
                val mid = grid[mr][mc]
                if (mid != '.' && belongsToSide(mid, !redTurn) && grid[tr][tc] == '.') {
                    out.add(Move(r, c, tr, tc, mr, mc))
                }
            }
        }
        return out
    }

    private fun generateSimpleMoves(grid: Array<CharArray>, redTurn: Boolean): List<Move> {
        val out = mutableListOf<Move>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = grid[r][c]
                if (!belongsToSide(p, redTurn)) continue
                for (dr in allowedRowDirs(p, redTurn)) {
                    for (dc in listOf(-1, 1)) {
                        val tr = r + dr
                        val tc = c + dc
                        if (tr in 0..7 && tc in 0..7 && grid[tr][tc] == '.' && abs(tr - r) == 1) {
                            out.add(Move(r, c, tr, tc))
                        }
                    }
                }
            }
        }
        return out
    }

    private fun allowedRowDirs(piece: Char, redTurn: Boolean): List<Int> = when {
        piece == 'R' || piece == 'B' -> listOf(-1, 1)
        redTurn -> listOf(-1)
        else -> listOf(1)
    }

    private fun belongsToSide(piece: Char, redTurn: Boolean): Boolean =
        if (redTurn) piece == 'r' || piece == 'R' else piece == 'b' || piece == 'B'

    private fun countPieces(grid: Array<CharArray>, redSide: Boolean): Int {
        var count = 0
        for (r in 0..7) {
            for (c in 0..7) {
                if (belongsToSide(grid[r][c], redSide)) count++
            }
        }
        return count
    }
}
