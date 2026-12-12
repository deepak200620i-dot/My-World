package com.myworld.feature.games

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stairs
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SportsEsports,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Couple Games",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            TextButton(onClick = onRefresh, enabled = !uiState.isBusy) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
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
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = GameViewHelper.iconForGame(gameType),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Text(
                                text = gameType.displayTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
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
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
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
    val p1Color = Color(0xFFD8436A)
    val p2Color = Color(0xFF3952B8)
    val myColor = if (mySeat == 1) p1Color else p2Color

    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Rounded.Casino, contentDescription = null, tint = myColor, modifier = Modifier.size(18.dp))
                    Text("Phase: ${board.phase}", style = MaterialTheme.typography.labelLarge)
                }
                AnimatedContent(targetState = board.currentRoll, label = "ludo_roll") { roll ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = "Roll: ${roll ?: "—"}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Visual 15x15 cross-shaped Ludo Board
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.5.dp, Color(0xFF6B535A), RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFFBF8)),
            ) {
                val cell = size.width / 15f

                // 4 corner yards
                drawRect(p1Color.copy(alpha = 0.22f), Offset(0f, 0f), Size(6 * cell, 6 * cell))
                drawRect(Color(0xFF2E9D63).copy(alpha = 0.20f), Offset(9 * cell, 0f), Size(6 * cell, 6 * cell))
                drawRect(p2Color.copy(alpha = 0.22f), Offset(9 * cell, 9 * cell), Size(6 * cell, 6 * cell))
                drawRect(Color(0xFFE09F3E).copy(alpha = 0.20f), Offset(0f, 9 * cell), Size(6 * cell, 6 * cell))

                // Home stretch arms
                for (c in 1..5) {
                    drawRect(p1Color.copy(alpha = 0.35f), Offset(c * cell, 7 * cell), Size(cell, cell))
                }
                for (c in 9..13) {
                    drawRect(p2Color.copy(alpha = 0.35f), Offset(c * cell, 7 * cell), Size(cell, cell))
                }
                // Start cells
                drawRect(p1Color.copy(alpha = 0.55f), Offset(1 * cell, 6 * cell), Size(cell, cell))
                drawRect(p2Color.copy(alpha = 0.55f), Offset(13 * cell, 8 * cell), Size(cell, cell))

                // Center home diamond box
                drawRect(Color(0xFFFFD9E2), Offset(6 * cell, 6 * cell), Size(3 * cell, 3 * cell))

                // Grid lines over track cells
                for (r in 0..14) {
                    for (c in 0..14) {
                        val inCrossArm = (r in 6..8) || (c in 6..8)
                        if (inCrossArm) {
                            drawRect(
                                color = Color(0x336B535A),
                                topLeft = Offset(c * cell, r * cell),
                                size = Size(cell, cell),
                                style = Stroke(width = 1f),
                            )
                        }
                    }
                }

                // Yard token slots (4 circles inside P1 & P2 yards)
                val p1YardSlots = listOf(Pair(1.5f, 1.5f), Pair(4.5f, 1.5f), Pair(1.5f, 4.5f), Pair(4.5f, 4.5f))
                val p2YardSlots = listOf(Pair(10.5f, 10.5f), Pair(13.5f, 10.5f), Pair(10.5f, 13.5f), Pair(13.5f, 13.5f))
                p1YardSlots.forEach { (cx, cy) ->
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = cell * 0.65f, center = Offset(cx * cell, cy * cell))
                }
                p2YardSlots.forEach { (cx, cy) ->
                    drawCircle(Color.White.copy(alpha = 0.7f), radius = cell * 0.65f, center = Offset(cx * cell, cy * cell))
                }

                // Draw tokens on exact grid coordinates
                fun drawPlayerTokens(tokens: List<Int>, seat: Int, color: Color, yardSlots: List<Pair<Float, Float>>) {
                    tokens.forEachIndexed { idx, step ->
                        val (gridX, gridY) = GameViewHelper.ludoBoardCoordinates(
                            seat = seat,
                            tokenIndex = idx,
                            step = step,
                            yardSlots = yardSlots,
                        )
                        val center = Offset(gridX * cell, gridY * cell)
                        val canMove = seat == mySeat && isMyTurn && board.phase == "MOVE" &&
                            GameViewHelper.canLudoTokenMove(step, board.currentRoll)
                        if (canMove) {
                            drawCircle(Color(0xFFFFD166), radius = cell * 0.56f, center = center)
                        }
                        drawCircle(color, radius = cell * 0.42f, center = center)
                        drawCircle(Color.White, radius = cell * 0.42f, center = center, style = Stroke(width = 2.5f))
                    }
                }
                drawPlayerTokens(board.p1Tokens, 1, p1Color, p1YardSlots)
                drawPlayerTokens(board.p2Tokens, 2, p2Color, p2YardSlots)
            }

            Text("Tap Your Token Below (You = ${if (mySeat == 1) "Rose" else "Indigo"})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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

            Text("Partner Tokens", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                oppTokens.forEachIndexed { idx, step ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("P#${idx + 1}", style = MaterialTheme.typography.labelSmall)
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
        Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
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

    fun iconForGame(type: GameType): ImageVector = when (type) {
        GameType.CHESS -> Icons.Rounded.Shield
        GameType.CHECKERS -> Icons.Rounded.RadioButtonChecked
        GameType.SNAKES_AND_LADDERS -> Icons.Rounded.Stairs
        GameType.LUDO -> Icons.Rounded.Casino
    }

    private val LUDO_OUTER_TRACK: List<Pair<Int, Int>> = buildList {
        for (c in 1..5) add(6 to c)
        for (r in 5 downTo 0) add(r to 6)
        add(0 to 7)
        add(0 to 8)
        for (r in 1..5) add(r to 8)
        for (c in 9..14) add(6 to c)
        add(7 to 14)
        add(8 to 14)
        for (c in 13 downTo 9) add(8 to c)
        for (r in 9..14) add(r to 8)
        add(14 to 7)
        add(14 to 6)
        for (r in 13 downTo 9) add(r to 6)
        for (c in 5 downTo 0) add(8 to c)
        add(7 to 0)
        add(6 to 0)
    }

    fun ludoBoardCoordinates(
        seat: Int,
        tokenIndex: Int,
        step: Int,
        yardSlots: List<Pair<Float, Float>>,
    ): Pair<Float, Float> {
        if (step < 0) {
            return yardSlots.getOrElse(tokenIndex) { 1.5f to 1.5f }
        }
        if (step >= 56) {
            return if (seat == 1) 6.9f to 7.5f else 8.1f to 7.5f
        }
        if (step in 51..55) {
            val offset = step - 51
            val col = if (seat == 1) 1 + offset else 13 - offset
            return (col + 0.5f) to 7.5f
        }
        val startOffset = if (seat == 1) 0 else 26
        val (row, col) = LUDO_OUTER_TRACK[(startOffset + step) % LUDO_OUTER_TRACK.size]
        val jitterX = if (tokenIndex % 2 == 0) -0.14f else 0.14f
        val jitterY = if (tokenIndex < 2) -0.14f else 0.14f
        return (col + 0.5f + jitterX) to (row + 0.5f + jitterY)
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
                        OutlinedButton(onClick = onStartAudioCall) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Voice")
                        }
                        Button(onClick = onStartVideoCall) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Video")
                        }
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
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (callState.isMuted) "Unmute" else "Mute",
                        )
                    }
                    IconButton(onClick = onToggleSpeaker) {
                        Icon(
                            imageVector = if (callState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                            contentDescription = if (callState.isSpeakerOn) "Speaker" else "Earpiece",
                        )
                    }
                    IconButton(onClick = onToggleFloating) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = if (callState.displayMode == CallDisplayMode.IN_APP_FLOATING) "Full" else "Float",
                        )
                    }
                    if (supportsSystemPip && (callState.isVideoEnabled || callState.hasRemoteVideoTrack) && !callState.isAudioOnlyFallback) {
                        IconButton(onClick = onEnterSystemPip) {
                            Icon(imageVector = Icons.Rounded.PictureInPictureAlt, contentDescription = "PiP")
                        }
                    }
                    IconButton(onClick = onEndCall) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End Call",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
