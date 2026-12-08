package com.myworld.feature.games

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.GameMoveCommand
import com.myworld.core.model.GameSession
import com.myworld.core.model.GameType
import com.myworld.core.network.ApiException
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.GameRepository
import com.myworld.core.network.SessionRepository
import com.myworld.core.network.WsConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class GamesUiState(
    val selectedSessionId: String? = null,
    val selectedFromSquare: String? = null,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val confirmForfeit: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GamesViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val gameRepository: GameRepository,
    private val webSocketClient: ChatWebSocketClient,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    val gameSessions: StateFlow<List<GameSession>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                gameRepository.observeSessions(session.couple.id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(GamesUiState())
    val uiState: StateFlow<GamesUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
        viewModelScope.launch {
            webSocketClient.connectionState.collectLatest { ws ->
                if (ws == WsConnectionState.CONNECTED) {
                    val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return@collectLatest
                    val activeId = _uiState.value.selectedSessionId
                    runCatching {
                        if (activeId != null) {
                            gameRepository.refreshSession(linked.couple.id, activeId)
                        } else {
                            gameRepository.refreshSessions(linked.couple.id)
                        }
                    }
                }
            }
        }
    }

    fun refreshAll() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                val activeId = _uiState.value.selectedSessionId
                if (activeId != null) {
                    gameRepository.refreshSession(linked.couple.id, activeId)
                }
                gameRepository.refreshSessions(linked.couple.id)
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, statusBanner = null) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusBanner = "Cached games shown (${readableError(err)})",
                    )
                }
            }
        }
    }

    fun startNewGame(gameType: GameType) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, selectedFromSquare = null) }
            runCatching {
                gameRepository.createSession(linked.couple.id, gameType)
            }.onSuccess { created ->
                _uiState.update { it.copy(isBusy = false, selectedSessionId = created.id) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun openSession(sessionId: String) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        _uiState.update { it.copy(selectedSessionId = sessionId, selectedFromSquare = null, errorMessage = null) }
        viewModelScope.launch {
            runCatching { gameRepository.refreshSession(linked.couple.id, sessionId) }
        }
    }

    fun closeSession() {
        _uiState.update { it.copy(selectedSessionId = null, selectedFromSquare = null, errorMessage = null, confirmForfeit = false) }
    }

    fun onSquareTapped(session: GameSession, square: String) {
        val currentFrom = _uiState.value.selectedFromSquare
        if (currentFrom == null) {
            _uiState.update { it.copy(selectedFromSquare = square, errorMessage = null) }
            return
        }
        if (currentFrom == square) {
            _uiState.update { it.copy(selectedFromSquare = null) }
            return
        }
        submitMove(session, GameMoveCommand(from = currentFrom, to = square))
    }

    fun clearSelectedSquare() {
        _uiState.update { it.copy(selectedFromSquare = null) }
    }

    fun rollDice(session: GameSession) {
        submitMove(session, GameMoveCommand(action = "ROLL"))
    }

    fun moveLudoToken(session: GameSession, tokenIndex: Int) {
        submitMove(session, GameMoveCommand(action = "MOVE", tokenIndex = tokenIndex))
    }

    fun requestForfeitConfirmation() = _uiState.update { it.copy(confirmForfeit = true) }
    fun dismissForfeitConfirmation() = _uiState.update { it.copy(confirmForfeit = false) }

    fun confirmForfeit(session: GameSession) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, confirmForfeit = false, errorMessage = null) }
            runCatching { gameRepository.forfeitSession(linked.couple.id, session.id) }
                .onSuccess { _uiState.update { it.copy(isBusy = false) } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) } }
        }
    }

    private fun submitMove(session: GameSession, command: GameMoveCommand) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                gameRepository.submitMove(linked.couple.id, session, command)
            }.onSuccess {
                _uiState.update { it.copy(isBusy = false, selectedFromSquare = null) }
            }.onFailure { err ->
                if (err is ApiException && err.httpStatus == 409) {
                    runCatching { gameRepository.refreshSession(linked.couple.id, session.id) }
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        selectedFromSquare = null,
                        errorMessage = readableError(err),
                    )
                }
            }
        }
    }

    private fun readableError(err: Throwable): String =
        if (err is ApiException) err.message else err.message ?: "Request failed"
}
