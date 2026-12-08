package com.myworld.feature.games

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myworld.core.designsystem.components.StatePlaceholder
import com.myworld.core.model.ActiveCallState
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CallDisplayMode
import com.myworld.core.model.CallPhase
import com.myworld.core.model.GameBoardSnapshot
import com.myworld.core.model.GameSession
import com.myworld.core.model.GameType

@Composable
fun GamesRoute(
    modifier: Modifier = Modifier,
    callState: ActiveCallState = ActiveCallState(),
    supportsSystemPip: Boolean = false,
    onStartGameAudioCall: () -> Unit = {},
    onStartGameVideoCall: () -> Unit = {},
    onToggleMuteCall: () -> Unit = {},
    onToggleSpeakerCall: () -> Unit = {},
    onToggleFloatingCall: () -> Unit = {},
    onEnterSystemPip: () -> Unit = {},
    onEndCall: () -> Unit = {},
    viewModel: GamesViewModel = hiltViewModel(),
) {
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val sessions by viewModel.gameSessions.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val linked = session as? AppSessionState.Linked
    if (linked == null) {
        StatePlaceholder(
            title = "Couple Games Unavailable",
            description = "Link with your partner to play Ludo, Chess, Snakes & Ladders, and Checkers together.",
            modifier = modifier.fillMaxSize(),
        )
        return
    }

    val activeSession = sessions.firstOrNull { it.id == uiState.selectedSessionId }
    if (activeSession != null) {
        ActiveGameMatchScreen(
            session = activeSession,
            myUserId = linked.user.id,
            uiState = uiState,
            callState = callState,
            supportsSystemPip = supportsSystemPip,
            onRefresh = viewModel::refreshAll,
            onBack = viewModel::closeSession,
            onSquareTap = { sq -> viewModel.onSquareTapped(activeSession, sq) },
            onRollDice = { viewModel.rollDice(activeSession) },
            onMoveLudoToken = { idx -> viewModel.moveLudoToken(activeSession, idx) },
            onRequestForfeit = viewModel::requestForfeitConfirmation,
            onDismissForfeit = viewModel::dismissForfeitConfirmation,
            onConfirmForfeit = { viewModel.confirmForfeit(activeSession) },
            onStartGameAudioCall = onStartGameAudioCall,
            onStartGameVideoCall = onStartGameVideoCall,
            onToggleMuteCall = onToggleMuteCall,
            onToggleSpeakerCall = onToggleSpeakerCall,
            onToggleFloatingCall = onToggleFloatingCall,
            onEnterSystemPip = onEnterSystemPip,
            onEndCall = onEndCall,
            modifier = modifier,
        )
        return
    }

    GamesLobbyScreen(
        sessions = sessions,
        myUserId = linked.user.id,
        uiState = uiState,
        onRefresh = viewModel::refreshAll,
        onStartNewGame = viewModel::startNewGame,
        onOpenSession = viewModel::openSession,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GamesLobbyScreen(
    sessions: List<GameSession>,
    myUserId: String,
    uiState: GamesUiState,
    onRefresh: () -> Unit,
    onStartNewGame: (GameType) -> Unit,
    onOpenSession: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Couple Games",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            TextButton(onClick = onRefresh, enabled = !uiState.isBusy) {
                Text("Sync")
            }
        }

        if (uiState.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        uiState.statusBanner?.let { banner ->
            Text(banner, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        uiState.errorMessage?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GameType.entries.forEach { gameType ->
                Card(
                    modifier = Modifier.fillMaxWidth(0.48f),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = gameType.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = gameType.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                        Button(
                            onClick = { onStartNewGame(gameType) },
                            enabled = !uiState.isBusy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Play")
                        }
                    }
                }
            }
        }

        Text(
            text = "Recent & Active Matches",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        if (sessions.isEmpty()) {
            StatePlaceholder(
                title = "No Matches Yet",
                description = "Start Ludo, Chess, Snakes & Ladders, or Checkers above!",
                modifier = Modifier.fillMaxSize(),
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sessions, key = { it.id }) { item ->
                val statusBadge = when {
                    item.status == "ACTIVE" && item.currentTurnUserId == myUserId -> "Your Turn"
                    item.status == "ACTIVE" -> "Partner's Turn"
                    item.winnerUserId == myUserId -> "You Won!"
                    item.winnerUserId != null -> "Partner Won"
                    else -> item.status
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenSession(item.id) },
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = item.gameType.displayTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Moves: ${item.moveCount} • v${item.stateVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            color = if (statusBadge == "Your Turn") {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = statusBadge,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveGameMatchScreen(
    session: GameSession,
    myUserId: String,
    uiState: GamesUiState,
    callState: ActiveCallState,
    supportsSystemPip: Boolean,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onSquareTap: (String) -> Unit,
    onRollDice: () -> Unit,
    onMoveLudoToken: (Int) -> Unit,
    onRequestForfeit: () -> Unit,
    onDismissForfeit: () -> Unit,
    onConfirmForfeit: () -> Unit,
    onStartGameAudioCall: () -> Unit,
    onStartGameVideoCall: () -> Unit,
    onToggleMuteCall: () -> Unit,
    onToggleSpeakerCall: () -> Unit,
    onToggleFloatingCall: () -> Unit,
    onEnterSystemPip: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mySeat = GameViewHelper.seatForUser(session, myUserId)
    val isMyTurn = session.status == "ACTIVE" && session.currentTurnUserId == myUserId
    val headerStatus = when {
        session.status == "ACTIVE" && isMyTurn -> "Your Turn (Seat P$mySeat)"
        session.status == "ACTIVE" -> "Waiting for Partner..."
        session.winnerUserId == myUserId -> "Victory! (${session.endedReason ?: session.status})"
        session.winnerUserId != null -> "Partner Won (${session.endedReason ?: session.status})"
        else -> "Ended (${session.endedReason ?: session.status})"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("← Lobby") }
            Text(
                text = session.gameType.displayTitle,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            TextButton(onClick = onRefresh, enabled = !uiState.isBusy) { Text("Sync") }
        }

        if (uiState.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isMyTurn) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            ),
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(headerStatus, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("v${session.stateVersion}", style = MaterialTheme.typography.labelSmall)
            }
        }

        uiState.errorMessage?.let { err ->
            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        InGameCommunicationBar(
            callState = callState,
            supportsSystemPip = supportsSystemPip,
            onStartAudioCall = onStartGameAudioCall,
            onStartVideoCall = onStartGameVideoCall,
            onToggleMute = onToggleMuteCall,
            onToggleSpeaker = onToggleSpeakerCall,
            onToggleFloating = onToggleFloatingCall,
            onEnterSystemPip = onEnterSystemPip,
            onEndCall = onEndCall,
        )

        when (val board = session.board) {
            is GameBoardSnapshot.Chess -> ChessBoardView(
                board = board,
                isMyTurn = isMyTurn,
                flipBoard = mySeat == 2,
                selectedSquare = uiState.selectedFromSquare,
                onSquareTap = onSquareTap,
            )
            is GameBoardSnapshot.Checkers -> CheckersBoardView(
                board = board,
                isMyTurn = isMyTurn,
                flipBoard = mySeat == 2,
                selectedSquare = uiState.selectedFromSquare ?: board.forcedFrom,
                onSquareTap = onSquareTap,
            )
            is GameBoardSnapshot.SnakesLadders -> SnakesLaddersBoardView(
                board = board,
                mySeat = mySeat,
                isMyTurn = isMyTurn,
                isBusy = uiState.isBusy,
                onRollDice = onRollDice,
            )
            is GameBoardSnapshot.Ludo -> LudoBoardView(
                board = board,
                mySeat = mySeat,
                isMyTurn = isMyTurn,
                isBusy = uiState.isBusy,
                onRollDice = onRollDice,
                onMoveToken = onMoveLudoToken,
            )
            null -> Text("Unable to render board state.")
        }

        if (session.status == "ACTIVE") {
            OutlinedButton(
                onClick = onRequestForfeit,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Forfeit Match", color = MaterialTheme.colorScheme.error)
            }
        }

        if (session.recentMoves.isNotEmpty()) {
            Text(
                text = "Recent Moves",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            session.recentMoves.takeLast(6).reversed().forEach { mv ->
                Text(
                    text = "#${mv.sequence}: ${mv.summary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (uiState.confirmForfeit) {
        AlertDialog(
            onDismissRequest = onDismissForfeit,
            title = { Text("Forfeit Match?") },
            text = { Text("Ending this match will award the win to your partner.") },
            confirmButton = {
                Button(onClick = onConfirmForfeit) { Text("Forfeit") }
            },
            dismissButton = {
                TextButton(onClick = onDismissForfeit) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ChessBoardView(
    board: GameBoardSnapshot.Chess,
    isMyTurn: Boolean,
    flipBoard: Boolean,
    selectedSquare: String?,
    onSquareTap: (String) -> Unit,
) {
    if (board.inCheck) {
        Text(
            text = "Check!",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
    }
    board.lastMove?.let {
        Text("Last move: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val rowIndices = if (flipBoard) (7 downTo 0).toList() else (0..7).toList()
    val colIndices = if (flipBoard) (7 downTo 0).toList() else (0..7).toList()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        rowIndices.forEach { r ->
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                colIndices.forEach { c ->
                    val sq = GameViewHelper.algebraicSquare(r, c)
                    val piece = board.rows.getOrNull(r)?.getOrNull(c) ?: '.'
                    val isDark = (r + c) % 2 == 1
                    val isSelected = selectedSquare == sq
                    val bg = when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        isDark -> Color(0xFFB58863)
                        else -> Color(0xFFF0D9B5)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(bg)
                            .clickable(enabled = isMyTurn) { onSquareTap(sq) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (piece != '.') {
                            Text(
                                text = GameViewHelper.chessUnicode(piece),
                                fontSize = 24.sp,
                                color = Color.Black,
                            )
                        }
                    }
                }
            }
        }
    }
    Text(
        text = if (isMyTurn) "Tap a piece then tap its destination square." else "Opponent's turn.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CheckersBoardView(
    board: GameBoardSnapshot.Checkers,
    isMyTurn: Boolean,
    flipBoard: Boolean,
    selectedSquare: String?,
    onSquareTap: (String) -> Unit,
) {
    board.forcedFrom?.let {
        Text("Continue capture jump from $it", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
    board.lastMove?.let {
        Text("Last move: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val rowIndices = if (flipBoard) (7 downTo 0).toList() else (0..7).toList()
    val colIndices = if (flipBoard) (7 downTo 0).toList() else (0..7).toList()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        rowIndices.forEach { r ->
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                colIndices.forEach { c ->
                    val sq = GameViewHelper.algebraicSquare(r, c)
                    val piece = board.rows.getOrNull(r)?.getOrNull(c) ?: '.'
                    val isDark = (r + c) % 2 == 1
                    val isSelected = selectedSquare == sq
                    val bg = when {
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        isDark -> Color(0xFF4E342E)
                        else -> Color(0xFFEDE0D4)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(bg)
                            .clickable(enabled = isMyTurn && isDark) { onSquareTap(sq) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (piece != '.') {
                            val isRed = piece == 'r' || piece == 'R'
                            val isKing = piece == 'R' || piece == 'B'
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (isRed) Color(0xFFD32F2F) else Color(0xFF212121))
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isKing) {
                                    Text("★", color = Color(0xFFFFD54F), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SnakesLaddersBoardView(
    board: GameBoardSnapshot.SnakesLadders,
    mySeat: Int,
    isMyTurn: Boolean,
    isBusy: Boolean,
    onRollDice: () -> Unit,
) {
    board.lastEvent?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "You (P$mySeat): #${if (mySeat == 1) board.playerOnePos else board.playerTwoPos}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Last Die: ${board.lastRoll ?: "—"}",
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            text = "Partner: #${if (mySeat == 1) board.playerTwoPos else board.playerOnePos}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary,
        )
    }

    // 10x10 serpentine grid (100 top-left down to 1 bottom-left)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(2.dp, MaterialTheme.colorScheme.outline),
    ) {
        for (rowIdx in 0..9) {
            val topRank = 9 - rowIdx
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                for (colIdx in 0..9) {
                    val cellNumber = if (topRank % 2 == 0) {
                        topRank * 10 + colIdx + 1
                    } else {
                        topRank * 10 + (10 - colIdx)
                    }
                    val hasP1 = board.playerOnePos == cellNumber
                    val hasP2 = board.playerTwoPos == cellNumber
                    val ladderDest = GameViewHelper.LADDERS[cellNumber]
                    val snakeDest = GameViewHelper.SNAKES[cellNumber]
                    val bg = when {
                        ladderDest != null -> Color(0xFFE8F5E9)
                        snakeDest != null -> Color(0xFFFFEBEE)
                        (rowIdx + colIdx) % 2 == 0 -> Color(0xFFFFF8E1)
                        else -> Color(0xFFFFFFFF)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(bg)
                            .border(0.5.dp, Color(0x22000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = when {
                                ladderDest != null -> "${cellNumber}↑"
                                snakeDest != null -> "${cellNumber}↓"
                                else -> cellNumber.toString()
                            },
                            fontSize = 9.sp,
                            color = Color(0xFF424242),
                        )
                        if (hasP1 || hasP2) {
                            Row(
                                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (hasP1) Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFD32F2F)))
                                if (hasP2) Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF1976D2)))
                            }
                        }
                    }
                }
            }
        }
    }

    Button(
        onClick = onRollDice,
        enabled = isMyTurn && !isBusy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(if (isMyTurn) "Roll Die (1–6)" else "Waiting for Partner's Roll")
    }
}

@Composable
private fun LudoBoardView(
    board: GameBoardSnapshot.Ludo,
    mySeat: Int,
    isMyTurn: Boolean,
    isBusy: Boolean,
    onRollDice: () -> Unit,
    onMoveToken: (Int) -> Unit,
) {
    board.lastEvent?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }

    val myTokens = if (mySeat == 1) board.p1Tokens else board.p2Tokens
    val oppTokens = if (mySeat == 1) board.p2Tokens else board.p1Tokens

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Phase: ${board.phase}", style = MaterialTheme.typography.labelLarge)
                Text("Current Roll: ${board.currentRoll ?: "—"}", style = MaterialTheme.typography.labelLarge)
            }

            Text("Your Tokens (P$mySeat)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                myTokens.forEachIndexed { idx, step ->
                    val canMove = isMyTurn && board.phase == "MOVE" && GameViewHelper.canLudoTokenMove(step, board.currentRoll)
                    OutlinedButton(
                        onClick = { onMoveToken(idx) },
                        enabled = canMove && !isBusy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("T${idx + 1}", fontWeight = FontWeight.Bold)
                            Text(GameViewHelper.formatLudoStep(step), fontSize = 10.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text("Partner Tokens", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                oppTokens.forEachIndexed { idx, step ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("P#${idx + 1}", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = GameViewHelper.formatLudoStep(step),
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }

    Button(
        onClick = onRollDice,
        enabled = isMyTurn && board.phase == "ROLL" && !isBusy,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            when {
                !isMyTurn -> "Waiting for Partner"
                board.phase == "ROLL" -> "Roll Ludo Die"
                else -> "Tap a Highlighted Token Above to Move"
            },
        )
    }
}

object GameViewHelper {
    val LADDERS: Map<Int, Int> = mapOf(
        4 to 14, 9 to 31, 20 to 38, 28 to 84,
        40 to 59, 51 to 67, 63 to 81, 71 to 91,
    )
    val SNAKES: Map<Int, Int> = mapOf(
        17 to 7, 54 to 34, 62 to 19, 64 to 60,
        87 to 24, 93 to 73, 95 to 75, 99 to 78,
    )

    fun seatForUser(session: GameSession, userId: String): Int =
        if (session.playerTwoId == userId) 2 else 1

    fun algebraicSquare(row: Int, col: Int): String = "${'a' + col}${8 - row}"

    fun chessUnicode(piece: Char): String = when (piece) {
        'K' -> "♔"
        'Q' -> "♕"
        'R' -> "♖"
        'B' -> "♗"
        'N' -> "♘"
        'P' -> "♙"
        'k' -> "♚"
        'q' -> "♛"
        'r' -> "♜"
        'b' -> "♝"
        'n' -> "♞"
        'p' -> "♟"
        else -> ""
    }

    fun canLudoTokenMove(step: Int, roll: Int?): Boolean {
        if (roll == null) return false
        return when {
            step == 56 -> false
            step == -1 -> roll == 6
            else -> step + roll <= 56
        }
    }

    fun formatLudoStep(step: Int): String = when {
        step < 0 -> "Yard"
        step == 56 -> "Home!"
        else -> "Step $step"
    }
}

@Composable
private fun InGameCommunicationBar(
    callState: ActiveCallState,
    supportsSystemPip: Boolean,
    onStartAudioCall: () -> Unit,
    onStartVideoCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleFloating: () -> Unit,
    onEnterSystemPip: () -> Unit,
    onEndCall: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (callState.phase == CallPhase.IDLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "In-Game Voice & Video",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onStartAudioCall) { Text("Voice Call") }
                        Button(onClick = onStartVideoCall) { Text("Video") }
                    }
                }
            } else {
                Text(
                    text = buildString {
                        append("Call: ${callState.phase.name}")
                        if (callState.isAudioOnlyFallback) append(" (Voice fallback)")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedButton(onClick = onToggleMute, modifier = Modifier.weight(1f)) {
                        Text(if (callState.isMuted) "Unmute" else "Mute")
                    }
                    OutlinedButton(onClick = onToggleSpeaker, modifier = Modifier.weight(1f)) {
                        Text(if (callState.isSpeakerOn) "Spkr" else "Ear")
                    }
                    OutlinedButton(onClick = onToggleFloating, modifier = Modifier.weight(1f)) {
                        Text(if (callState.displayMode == CallDisplayMode.IN_APP_FLOATING) "Full" else "Float")
                    }
                    if (supportsSystemPip && (callState.isVideoEnabled || callState.hasRemoteVideoTrack) && !callState.isAudioOnlyFallback) {
                        OutlinedButton(onClick = onEnterSystemPip) { Text("PiP") }
                    }
                    TextButton(onClick = onEndCall) {
                        Text("End", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}
