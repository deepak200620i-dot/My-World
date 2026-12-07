package com.myworld.feature.chat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.ChatMessage
import com.myworld.core.model.DeleteMessageScope
import com.myworld.core.model.MessageSyncState
import com.myworld.core.model.SharedChatThemeId
import com.myworld.core.model.UpdateCoupleSettingsInput
import com.myworld.core.network.ApiException
import com.myworld.core.network.ChatRepository
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.CoupleRealtimeEvent
import com.myworld.core.network.SessionRepository
import com.myworld.core.network.WsConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ChatMessageUiItem(
    val source: ChatMessage,
    val clientMessageId: String,
    val isMine: Boolean,
    val displayText: String,
    val isDeletedTombstone: Boolean,
    val replyPreview: String?,
    val syncState: MessageSyncState,
)

@Immutable
data class ChatScreenUiState(
    val draftText: String = "",
    val replyTarget: ChatMessage? = null,
    val selectedMessage: ChatMessage? = null,
    val partnerTyping: Boolean = false,
    val isLoadingOlder: Boolean = false,
    val hasMoreHistory: Boolean = true,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val themePickerOpen: Boolean = false,
    val nicknameDialogOpen: Boolean = false,
    val myNicknameInput: String = "",
    val partnerNicknameInput: String = "",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val chatRepository: ChatRepository,
    private val webSocketClient: ChatWebSocketClient,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state
    val wsState: StateFlow<WsConnectionState> = webSocketClient.connectionState

    private val _uiState = MutableStateFlow(ChatScreenUiState())
    val uiState: StateFlow<ChatScreenUiState> = _uiState.asStateFlow()

    private var typingClearJob: Job? = null
    private var lastTypingSentMs = 0L

    val pagedMessages: Flow<PagingData<ChatMessageUiItem>> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                val myId = session.user.id
                chatRepository.pagingMessages(session.couple.id).map { pagingData ->
                    pagingData.map { msg -> msg.toUiItem(myId) }
                }
            } else {
                flowOf(PagingData.empty())
            }
        }
        .cachedIn(viewModelScope)

    init {
        viewModelScope.launch {
            webSocketClient.events.collectLatest { event ->
                val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return@collectLatest
                when (event) {
                    is CoupleRealtimeEvent.TypingState -> {
                        if (event.userId != linked.user.id) {
                            _uiState.update { it.copy(partnerTyping = event.isTyping) }
                            typingClearJob?.cancel()
                            if (event.isTyping) {
                                typingClearJob = viewModelScope.launch {
                                    delay(5_000L)
                                    _uiState.update { it.copy(partnerTyping = false) }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun onDraftChanged(text: String) {
        val clipped = text.take(4000)
        _uiState.update { it.copy(draftText = clipped, errorMessage = null) }
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (!linked.user.typingIndicatorsEnabled) return
        val now = System.currentTimeMillis()
        if (clipped.isNotBlank() && now - lastTypingSentMs > 2_000L) {
            lastTypingSentMs = now
            webSocketClient.sendTyping(linked.couple.id, true)
        } else if (clipped.isBlank()) {
            webSocketClient.sendTyping(linked.couple.id, false)
        }
    }

    fun sendDraft() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val text = _uiState.value.draftText.trim()
        if (text.isEmpty()) return
        val reply = _uiState.value.replyTarget
        _uiState.update { it.copy(draftText = "", replyTarget = null, errorMessage = null) }
        if (linked.user.typingIndicatorsEnabled) {
            webSocketClient.sendTyping(linked.couple.id, false)
        }
        viewModelScope.launch {
            chatRepository.sendTextMessage(
                coupleId = linked.couple.id,
                senderId = linked.user.id,
                body = text,
                replyToMessageId = reply?.serverMessageId,
                replyPreviewBody = reply?.body,
            )
        }
    }

    fun retryMessage(clientMessageId: String) {
        viewModelScope.launch {
            chatRepository.retryMessage(clientMessageId)
        }
    }

    fun markVisibleRead(serverMessageIds: List<String>) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (serverMessageIds.isEmpty()) return
        viewModelScope.launch {
            chatRepository.markMessagesRead(linked.couple.id, serverMessageIds)
        }
    }

    fun loadOlderHistory() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (_uiState.value.isLoadingOlder) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlder = true, errorMessage = null) }
            runCatching { chatRepository.loadOlderHistory(linked.couple.id) }
                .onSuccess { hasMore ->
                    _uiState.update { it.copy(isLoadingOlder = false, hasMoreHistory = hasMore) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingOlder = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun syncNow() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            runCatching {
                chatRepository.flushAllPendingOutbox()
                chatRepository.syncForward(linked.couple.id, linked.user.id)
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = readableError(err)) }
            }
        }
    }

    fun openMessageActions(message: ChatMessage) {
        _uiState.update { it.copy(selectedMessage = message, errorMessage = null) }
    }

    fun closeMessageActions() {
        _uiState.update { it.copy(selectedMessage = null) }
    }

    fun setReplyTarget(message: ChatMessage?) {
        _uiState.update { it.copy(replyTarget = message, selectedMessage = null) }
    }

    fun deleteMessage(message: ChatMessage, scope: DeleteMessageScope) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        _uiState.update { it.copy(selectedMessage = null, isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching { chatRepository.deleteMessage(linked.couple.id, message, scope) }
                .onSuccess { _uiState.update { it.copy(isBusy = false) } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) } }
        }
    }

    fun openThemePicker() {
        _uiState.update { it.copy(themePickerOpen = true, errorMessage = null, statusMessage = null) }
    }

    fun closeThemePicker() {
        _uiState.update { it.copy(themePickerOpen = false, errorMessage = null) }
    }

    fun selectChatTheme(themeId: SharedChatThemeId) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                sessionRepository.updateCoupleSettings(
                    coupleId = linked.couple.id,
                    input = UpdateCoupleSettingsInput(
                        expectedVersion = linked.couple.version,
                        sharedThemeId = themeId,
                    ),
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        themePickerOpen = false,
                        statusMessage = "Chat theme synced: ${themeId.displayName}",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun openNicknameDialog() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val me = linked.couple.members.firstOrNull { it.userId == linked.user.id }
        val partner = linked.couple.members.firstOrNull { it.userId != linked.user.id }
        _uiState.update {
            it.copy(
                nicknameDialogOpen = true,
                errorMessage = null,
                statusMessage = null,
                myNicknameInput = me?.sharedNickname.orEmpty(),
                partnerNicknameInput = partner?.sharedNickname.orEmpty(),
            )
        }
    }

    fun closeNicknameDialog() {
        _uiState.update { it.copy(nicknameDialogOpen = false, errorMessage = null) }
    }

    fun onMyNicknameChanged(value: String) {
        _uiState.update { it.copy(myNicknameInput = value.take(60)) }
    }

    fun onPartnerNicknameChanged(value: String) {
        _uiState.update { it.copy(partnerNicknameInput = value.take(60)) }
    }

    fun saveNicknames() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (_uiState.value.isBusy) return
        val partner = linked.couple.members.firstOrNull { it.userId != linked.user.id }
        val updates = buildMap<String, String?> {
            put(linked.user.id, _uiState.value.myNicknameInput.trim().takeIf { it.isNotEmpty() })
            if (partner != null) {
                put(partner.userId, _uiState.value.partnerNicknameInput.trim().takeIf { it.isNotEmpty() })
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching {
                sessionRepository.updateCoupleSettings(
                    coupleId = linked.couple.id,
                    input = UpdateCoupleSettingsInput(
                        expectedVersion = linked.couple.version,
                        memberNicknames = updates,
                    ),
                )
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        nicknameDialogOpen = false,
                        statusMessage = "Shared nicknames synced",
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
            }
        }
    }

    private fun ChatMessage.toUiItem(myUserId: String): ChatMessageUiItem {
        val deleted = syncState == MessageSyncState.DELETED_FOR_EVERYONE
        return ChatMessageUiItem(
            source = this,
            clientMessageId = clientMessageId,
            isMine = senderId == myUserId,
            displayText = if (deleted) "This message was deleted" else body.orEmpty(),
            isDeletedTombstone = deleted,
            replyPreview = if (deleted) null else replyPreviewBody,
            syncState = syncState,
        )
    }

    private fun readableError(err: Throwable): String = when (err) {
        is ApiException -> err.message
        else -> err.message ?: "Unable to sync right now."
    }
}
