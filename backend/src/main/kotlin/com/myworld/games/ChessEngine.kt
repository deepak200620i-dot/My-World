package com.myworld.games

import com.fasterxml.jackson.databind.ObjectMapper
import com.myworld.shared.BadRequestException
import kotlin.math.abs

class ChessEngine(
    private val objectMapper: ObjectMapper,
) {
    fun initialStateJson(): String {
        val initial = ChessBoardState(
            rows = listOf(
                "rnbqkbnr",
                "pppppppp",
                "........",
                "........",
                "........",
                "........",
                "PPPPPPPP",
                "RNBQKBNR",
            ),
            whiteTurn = true,
            castlingRights = "KQkq",
        )
        return objectMapper.writeValueAsString(initial)
    }

    fun applyMove(stateJson: String, seat: Int, input: GameMoveInput): EngineStepResult {
        val state = objectMapper.readValue(stateJson, ChessBoardState::class.java)
        val expectedSeat = if (state.whiteTurn) 1 else 2
        if (seat != expectedSeat) {
            throw BadRequestException("NOT_YOUR_TURN", "It is not your turn")
        }

        val fromRaw = input.from?.trim()?.lowercase()
            ?: throw BadRequestException("INVALID_MOVE", "Chess move requires 'from' square")
        val toRaw = input.to?.trim()?.lowercase()
            ?: throw BadRequestException("INVALID_MOVE", "Chess move requires 'to' square")
        val (fr, fc) = parseSquare(fromRaw)
        val (tr, tc) = parseSquare(toRaw)

        val grid = state.rows.map { it.toCharArray() }.toTypedArray()
        val piece = grid[fr][fc]
        if (piece == '.' || isWhitePiece(piece) != state.whiteTurn) {
            throw BadRequestException("INVALID_MOVE", "No friendly piece at $fromRaw")
        }

        val promotion = parsePromotion(input.promotion)
        val legal = generateLegalMoves(state, grid, state.whiteTurn)
        val matched = legal.firstOrNull {
            it.fr == fr && it.fc == fc && it.tr == tr && it.tc == tc &&
                (it.promotion == null || it.promotion == promotion)
        } ?: throw BadRequestException("ILLEGAL_MOVE", "Illegal chess move: $fromRaw -> $toRaw")

        val nextGrid = applyMoveToGrid(grid, matched, state.whiteTurn)
        val nextCastling = updateCastlingRights(state.castlingRights, matched, piece)
        val nextEnPassant = if (piece.uppercaseChar() == 'P' && abs(matched.tr - matched.fr) == 2) {
            toSquare((matched.fr + matched.tr) / 2, matched.fc)
        } else {
            null
        }
        val wasCapture = grid[matched.tr][matched.tc] != '.' || matched.isEnPassant
        val nextHalfMove = if (piece.uppercaseChar() == 'P' || wasCapture) 0 else state.halfMoveClock + 1
        val nextWhiteTurn = !state.whiteTurn
        val nextFullMove = if (state.whiteTurn) state.fullMoveNumber else state.fullMoveNumber + 1
        val opponentInCheck = isKingInCheck(nextGrid, nextWhiteTurn)
        val opponentLegal = generateLegalMoves(
            ChessBoardState(
                rows = nextGrid.map { String(it) },
                whiteTurn = nextWhiteTurn,
                castlingRights = nextCastling,
                enPassantSquare = nextEnPassant,
            ),
            nextGrid,
            nextWhiteTurn,
        )

        val moveLabel = "$fromRaw→$toRaw${if (opponentInCheck && opponentLegal.isEmpty()) "#" else if (opponentInCheck) "+" else ""}"
        val (outcome, reason) = when {
            opponentLegal.isEmpty() && opponentInCheck -> {
                (if (state.whiteTurn) GameOutcome.PLAYER_ONE_WIN else GameOutcome.PLAYER_TWO_WIN) to "CHECKMATE"
            }
            opponentLegal.isEmpty() && !opponentInCheck -> GameOutcome.DRAW to "STALEMATE"
            nextHalfMove >= 100 -> GameOutcome.DRAW to "FIFTY_MOVE_RULE"
            else -> GameOutcome.IN_PROGRESS to null
        }

        val nextState = ChessBoardState(
            rows = nextGrid.map { String(it) },
            whiteTurn = nextWhiteTurn,
            castlingRights = nextCastling,
            enPassantSquare = nextEnPassant,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            inCheck = opponentInCheck,
            lastMove = moveLabel,
        )
        return EngineStepResult(
            nextStateJson = objectMapper.writeValueAsString(nextState),
            nextTurnSeat = if (nextWhiteTurn) 1 else 2,
            outcome = outcome,
            endedReason = reason,
            summary = "Chess: $moveLabel",
        )
    }

    private data class CandidateMove(
        val fr: Int,
        val fc: Int,
        val tr: Int,
        val tc: Int,
        val promotion: Char? = null,
        val isEnPassant: Boolean = false,
        val castleSide: Char? = null,
    )

    private fun generateLegalMoves(
        state: ChessBoardState,
        grid: Array<CharArray>,
        white: Boolean,
    ): List<CandidateMove> {
        val pseudo = mutableListOf<CandidateMove>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = grid[r][c]
                if (p == '.' || isWhitePiece(p) != white) continue
                when (p.uppercaseChar()) {
                    'P' -> addPawnMoves(state, grid, r, c, white, pseudo)
                    'N' -> addJumpMoves(grid, r, c, white, KNIGHT_DELTAS, pseudo)
                    'B' -> addSlidingMoves(grid, r, c, white, BISHOP_DIRS, pseudo)
                    'R' -> addSlidingMoves(grid, r, c, white, ROOK_DIRS, pseudo)
                    'Q' -> addSlidingMoves(grid, r, c, white, QUEEN_DIRS, pseudo)
                    'K' -> {
                        addJumpMoves(grid, r, c, white, QUEEN_DIRS, pseudo)
                        addCastlingMoves(state, grid, r, c, white, pseudo)
                    }
                }
            }
        }
        return pseudo.filter { move ->
            val testGrid = applyMoveToGrid(grid.map { it.copyOf() }.toTypedArray(), move, white)
            !isKingInCheck(testGrid, white)
        }
    }

    private fun addPawnMoves(
        state: ChessBoardState,
        grid: Array<CharArray>,
        r: Int,
        c: Int,
        white: Boolean,
        out: MutableList<CandidateMove>,
    ) {
        val dir = if (white) -1 else 1
        val startRow = if (white) 6 else 1
        val promoRow = if (white) 0 else 7
        val oneR = r + dir
        if (oneR in 0..7 && grid[oneR][c] == '.') {
            if (oneR == promoRow) {
                listOf('Q', 'R', 'B', 'N').forEach { pr ->
                    out.add(CandidateMove(r, c, oneR, c, promotion = pr))
                }
            } else {
                out.add(CandidateMove(r, c, oneR, c))
                val twoR = r + dir * 2
                if (r == startRow && grid[twoR][c] == '.') {
                    out.add(CandidateMove(r, c, twoR, c))
                }
            }
        }
        for (dc in listOf(-1, 1)) {
            val nc = c + dc
            if (oneR !in 0..7 || nc !in 0..7) continue
            val target = grid[oneR][nc]
            if (target != '.' && isWhitePiece(target) != white) {
                if (oneR == promoRow) {
                    listOf('Q', 'R', 'B', 'N').forEach { pr ->
                        out.add(CandidateMove(r, c, oneR, nc, promotion = pr))
                    }
                } else {
                    out.add(CandidateMove(r, c, oneR, nc))
                }
            } else if (state.enPassantSquare == toSquare(oneR, nc)) {
                out.add(CandidateMove(r, c, oneR, nc, isEnPassant = true))
            }
        }
    }

    private fun addJumpMoves(
        grid: Array<CharArray>,
        r: Int,
        c: Int,
        white: Boolean,
        deltas: Array<Pair<Int, Int>>,
        out: MutableList<CandidateMove>,
    ) {
        for ((dr, dc) in deltas) {
            val nr = r + dr
            val nc = c + dc
            if (nr !in 0..7 || nc !in 0..7) continue
            val target = grid[nr][nc]
            if (target == '.' || isWhitePiece(target) != white) {
                out.add(CandidateMove(r, c, nr, nc))
            }
        }
    }

    private fun addSlidingMoves(
        grid: Array<CharArray>,
        r: Int,
        c: Int,
        white: Boolean,
        dirs: Array<Pair<Int, Int>>,
        out: MutableList<CandidateMove>,
    ) {
        for ((dr, dc) in dirs) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val target = grid[nr][nc]
                if (target == '.') {
                    out.add(CandidateMove(r, c, nr, nc))
                } else {
                    if (isWhitePiece(target) != white) {
                        out.add(CandidateMove(r, c, nr, nc))
                    }
                    break
                }
                nr += dr
                nc += dc
            }
        }
    }

    private fun addCastlingMoves(
        state: ChessBoardState,
        grid: Array<CharArray>,
        r: Int,
        c: Int,
        white: Boolean,
        out: MutableList<CandidateMove>,
    ) {
        val homeRow = if (white) 7 else 0
        if (r != homeRow || c != 4 || isKingInCheck(grid, white)) return
        val kingSideFlag = if (white) 'K' else 'k'
        val queenSideFlag = if (white) 'Q' else 'q'
        if (kingSideFlag in state.castlingRights &&
            grid[homeRow][5] == '.' && grid[homeRow][6] == '.' &&
            !isSquareAttacked(grid, homeRow, 5, !white) &&
            !isSquareAttacked(grid, homeRow, 6, !white)
        ) {
            out.add(CandidateMove(homeRow, 4, homeRow, 6, castleSide = 'K'))
        }
        if (queenSideFlag in state.castlingRights &&
            grid[homeRow][3] == '.' && grid[homeRow][2] == '.' && grid[homeRow][1] == '.' &&
            !isSquareAttacked(grid, homeRow, 3, !white) &&
            !isSquareAttacked(grid, homeRow, 2, !white)
        ) {
            out.add(CandidateMove(homeRow, 4, homeRow, 2, castleSide = 'Q'))
        }
    }

    private fun applyMoveToGrid(grid: Array<CharArray>, move: CandidateMove, white: Boolean): Array<CharArray> {
        val copy = grid.map { it.copyOf() }.toTypedArray()
        val moving = copy[move.fr][move.fc]
        copy[move.fr][move.fc] = '.'
        val finalPiece = if (move.promotion != null) {
            if (white) move.promotion.uppercaseChar() else move.promotion.lowercaseChar()
        } else {
            moving
        }
        copy[move.tr][move.tc] = finalPiece
        if (move.isEnPassant) {
            copy[move.fr][move.tc] = '.'
        }
        if (move.castleSide == 'K') {
            copy[move.tr][5] = copy[move.tr][7]
            copy[move.tr][7] = '.'
        } else if (move.castleSide == 'Q') {
            copy[move.tr][3] = copy[move.tr][0]
            copy[move.tr][0] = '.'
        }
        return copy
    }

    private fun updateCastlingRights(rights: String, move: CandidateMove, piece: Char): String {
        val set = rights.toCharArray().toMutableSet()
        when (piece) {
            'K' -> { set.remove('K'); set.remove('Q') }
            'k' -> { set.remove('k'); set.remove('q') }
            'R' -> {
                if (move.fr == 7 && move.fc == 7) set.remove('K')
                if (move.fr == 7 && move.fc == 0) set.remove('Q')
            }
            'r' -> {
                if (move.fr == 0 && move.fc == 7) set.remove('k')
                if (move.fr == 0 && move.fc == 0) set.remove('q')
            }
        }
        if (move.tr == 7 && move.tc == 7) set.remove('K')
        if (move.tr == 7 && move.tc == 0) set.remove('Q')
        if (move.tr == 0 && move.tc == 7) set.remove('k')
        if (move.tr == 0 && move.tc == 0) set.remove('q')
        return listOf('K', 'Q', 'k', 'q').filter { it in set }.joinToString("")
    }

    private fun isKingInCheck(grid: Array<CharArray>, white: Boolean): Boolean {
        val kingChar = if (white) 'K' else 'k'
        for (r in 0..7) {
            for (c in 0..7) {
                if (grid[r][c] == kingChar) {
                    return isSquareAttacked(grid, r, c, !white)
                }
            }
        }
        return false
    }

    private fun isSquareAttacked(grid: Array<CharArray>, r: Int, c: Int, byWhite: Boolean): Boolean {
        val pawnChar = if (byWhite) 'P' else 'p'
        val pawnAttackRow = if (byWhite) r + 1 else r - 1
        if (pawnAttackRow in 0..7) {
            if (c - 1 >= 0 && grid[pawnAttackRow][c - 1] == pawnChar) return true
            if (c + 1 <= 7 && grid[pawnAttackRow][c + 1] == pawnChar) return true
        }
        val knightChar = if (byWhite) 'N' else 'n'
        for ((dr, dc) in KNIGHT_DELTAS) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7 && grid[nr][nc] == knightChar) return true
        }
        val kingChar = if (byWhite) 'K' else 'k'
        for ((dr, dc) in QUEEN_DIRS) {
            val nr = r + dr
            val nc = c + dc
            if (nr in 0..7 && nc in 0..7 && grid[nr][nc] == kingChar) return true
        }
        val bishopChar = if (byWhite) 'B' else 'b'
        val queenChar = if (byWhite) 'Q' else 'q'
        for ((dr, dc) in BISHOP_DIRS) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = grid[nr][nc]
                if (p != '.') {
                    if (p == bishopChar || p == queenChar) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }
        val rookChar = if (byWhite) 'R' else 'r'
        for ((dr, dc) in ROOK_DIRS) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val p = grid[nr][nc]
                if (p != '.') {
                    if (p == rookChar || p == queenChar) return true
                    break
                }
                nr += dr
                nc += dc
            }
        }
        return false
    }

    private fun parsePromotion(raw: String?): Char {
        val c = raw?.trim()?.uppercase()?.firstOrNull() ?: 'Q'
        return if (c in setOf('Q', 'R', 'B', 'N')) c else 'Q'
    }

    private fun isWhitePiece(c: Char): Boolean = c in 'A'..'Z'

    companion object {
        private val KNIGHT_DELTAS = arrayOf(
            -2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1,
        )
        private val BISHOP_DIRS = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
        private val ROOK_DIRS = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
        private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

        fun parseSquare(sq: String): Pair<Int, Int> {
            if (sq.length != 2 || sq[0] !in 'a'..'h' || sq[1] !in '1'..'8') {
                throw BadRequestException("INVALID_SQUARE", "Invalid board square: $sq")
            }
            val col = sq[0] - 'a'
            val row = 8 - (sq[1] - '0')
            return row to col
        }

        fun toSquare(row: Int, col: Int): String = "${'a' + col}${8 - row}"
    }
}
