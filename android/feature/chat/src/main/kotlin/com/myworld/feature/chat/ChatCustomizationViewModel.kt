package com.myworld.feature.chat

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.map
import com.myworld.core.media.ImageCompressor
import com.myworld.core.media.VoiceNotePlayer
import com.myworld.core.media.VoiceNoteRecorder
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.ChatMessage
import com.myworld.core.model.DeleteMessageScope
import com.myworld.core.model.GifItem
import com.myworld.core.model.MessageSyncState
import com.myworld.core.model.MessageType
import com.myworld.core.model.SharedChatThemeId
import com.myworld.core.model.StickerItem
import com.myworld.core.model.UpdateCoupleSettingsInput
import com.myworld.core.network.ApiException
import com.myworld.core.network.ChatRepository
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.CoupleRealtimeEvent
import com.myworld.core.network.SessionRepository
import com.myworld.core.network.WsConnectionState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.isActive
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
    val attachTrayOpen: Boolean = false,
    val isRecordingVoice: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val playingAudioMessageId: String? = null,
    val stickerPickerOpen: Boolean = false,
    val stickerQuery: String = "",
    val selectedStickerCategory: String? = null,
    val stickers: List<StickerItem> = emptyList(),
    val gifs: List<GifItem> = emptyList(),
    val gifProviderConfigured: Boolean = false,
    val favoriteAssetIds: Set<String> = emptySet(),
    val resolvedMediaUrls: Map<String, String> = emptyMap(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val sessionRepository: SessionRepository,
    private val chatRepository: ChatRepository,
    private val webSocketClient: ChatWebSocketClient,
    private val imageCompressor: ImageCompressor,
    private val voiceNotePlayer: VoiceNotePlayer,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state
    val wsState: StateFlow<WsConnectionState> = webSocketClient.connectionState

    private val _uiState = MutableStateFlow(ChatScreenUiState())
    val uiState: StateFlow<ChatScreenUiState> = _uiState.asStateFlow()

    private val voiceRecorder = VoiceNoteRecorder(appContext)
    private var typingClearJob: Job? = null
    private var recordingTimerJob: Job? = null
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

    fun toggleAttachTray() {
        _uiState.update { it.copy(attachTrayOpen = !it.attachTrayOpen) }
    }

    fun sendPhotoUri(uri: Uri) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        _uiState.update { it.copy(attachTrayOpen = false, errorMessage = null) }
        viewModelScope.launch {
            runCatching {
                val prepared = imageCompressor.compressPhoto(uri)
                chatRepository.sendMediaMessage(
                    coupleId = linked.couple.id,
                    senderId = linked.user.id,
                    type = MessageType.IMAGE,
                    localUri = Uri.fromFile(prepared.file),
                    mimeType = prepared.mimeType,
                    fileName = prepared.fileName,
                    sizeBytes = prepared.sizeBytes,
                )
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = readableError(err)) }
            }
        }
    }

    fun sendSelectedFileOrVideo(uri: Uri, isVideo: Boolean) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        _uiState.update { it.copy(attachTrayOpen = false, errorMessage = null) }
        viewModelScope.launch {
            val meta = queryUriMetadata(uri)
            if (meta.sizeBytes <= 0L || meta.sizeBytes > MAX_FILE_SIZE_BYTES) {
                _uiState.update {
                    it.copy(errorMessage = "File must be between 1 byte and 200 MB.")
                }
                return@launch
            }
            val mime = meta.mimeType ?: if (isVideo) "video/mp4" else "application/pdf"
            val msgType = if (isVideo || mime.startsWith("video/")) MessageType.VIDEO else MessageType.FILE
            chatRepository.sendMediaMessage(
                coupleId = linked.couple.id,
                senderId = linked.user.id,
                type = msgType,
                localUri = uri,
                mimeType = mime,
                fileName = meta.displayName,
                sizeBytes = meta.sizeBytes,
            )
        }
    }

    fun startVoiceRecording() {
        if (_uiState.value.isRecordingVoice) return
        runCatching {
            voiceRecorder.startRecording()
            _uiState.update {
                it.copy(isRecordingVoice = true, recordingElapsedMs = 0L, attachTrayOpen = false, errorMessage = null)
            }
            recordingTimerJob?.cancel()
            recordingTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(500L)
                    _uiState.update { st -> st.copy(recordingElapsedMs = st.recordingElapsedMs + 500L) }
                }
            }
        }.onFailure { err ->
            _uiState.update { it.copy(errorMessage = readableError(err)) }
        }
    }

    fun stopAndSendVoiceNote() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        recordingTimerJob?.cancel()
        val recorded = voiceRecorder.stopRecording()
        _uiState.update { it.copy(isRecordingVoice = false, recordingElapsedMs = 0L) }
        if (recorded == null) return
        viewModelScope.launch {
            chatRepository.sendMediaMessage(
                coupleId = linked.couple.id,
                senderId = linked.user.id,
                type = MessageType.VOICE,
                localUri = Uri.fromFile(recorded.file),
                mimeType = recorded.mimeType,
                fileName = recorded.file.name,
                sizeBytes = recorded.sizeBytes,
                durationMs = recorded.durationMs,
            )
        }
    }

    fun cancelVoiceRecording() {
        recordingTimerJob?.cancel()
        voiceRecorder.cancelRecording()
        _uiState.update { it.copy(isRecordingVoice = false, recordingElapsedMs = 0L) }
    }

    fun toggleVoicePlayback(message: ChatMessage) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            val source = message.localMediaUri
                ?: message.mediaObjectId?.let { chatRepository.resolveSignedDownloadUrl(linked.couple.id, it) }
            if (source == null) {
                _uiState.update { it.copy(errorMessage = "Voice note is unavailable right now.") }
                return@launch
            }
            voiceNotePlayer.playOrToggle(
                key = message.clientMessageId,
                sourceUrlOrPath = source,
                onStateChanged = { playingKey ->
                    _uiState.update { it.copy(playingAudioMessageId = playingKey) }
                },
            )
        }
    }

    fun ensureMediaUrlResolved(mediaObjectId: String) {
        if (_uiState.value.resolvedMediaUrls.containsKey(mediaObjectId)) return
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        viewModelScope.launch {
            val url = chatRepository.resolveSignedDownloadUrl(linked.couple.id, mediaObjectId)
            if (url != null) {
                _uiState.update { st ->
                    st.copy(resolvedMediaUrls = st.resolvedMediaUrls + (mediaObjectId to url))
                }
            }
        }
    }

    fun openStickerPicker() {
        _uiState.update { it.copy(stickerPickerOpen = true, attachTrayOpen = false) }
        loadExpressions()
    }

    fun closeStickerPicker() {
        _uiState.update { it.copy(stickerPickerOpen = false) }
    }

    fun onStickerQueryChanged(query: String) {
        _uiState.update { it.copy(stickerQuery = query.take(40)) }
        loadExpressions()
    }

    fun onStickerCategorySelected(category: String?) {
        _uiState.update { it.copy(selectedStickerCategory = category) }
        loadExpressions()
    }

    fun sendSticker(sticker: StickerItem) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        _uiState.update { it.copy(stickerPickerOpen = false) }
        viewModelScope.launch {
            chatRepository.sendStickerMessage(linked.couple.id, linked.user.id, sticker)
        }
    }

    fun toggleFavoriteSticker(stickerId: String) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val nextFav = stickerId !in _uiState.value.favoriteAssetIds
        viewModelScope.launch {
            runCatching { chatRepository.toggleFavorite(linked.couple.id, stickerId, nextFav) }
                .onSuccess {
                    _uiState.update { st ->
                        val nextSet = if (nextFav) st.favoriteAssetIds + stickerId else st.favoriteAssetIds - stickerId
                        st.copy(favoriteAssetIds = nextSet)
                    }
                }
        }
    }

    private fun loadExpressions() {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        val state = _uiState.value
        val backendCategory = if (state.selectedStickerCategory == CATEGORY_FAVORITES) null else state.selectedStickerCategory
        viewModelScope.launch {
            runCatching {
                val catalog = chatRepository.getExpressionsCatalog(
                    coupleId = linked.couple.id,
                    category = backendCategory,
                    query = state.stickerQuery.takeIf { it.isNotBlank() },
                )
                val favs = chatRepository.getExpressionFavorites(linked.couple.id).toSet()
                val filteredStickers = if (state.selectedStickerCategory == CATEGORY_FAVORITES) {
                    catalog.stickers.filter { it.id in favs }
                } else {
                    catalog.stickers
                }
                _uiState.update {
                    it.copy(
                        stickers = filteredStickers,
                        gifs = catalog.gifs,
                        gifProviderConfigured = catalog.gifProviderConfigured,
                        favoriteAssetIds = favs,
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(errorMessage = readableError(err)) }
            }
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

    override fun onCleared() {
        voiceRecorder.cancelRecording()
        voiceNotePlayer.stop()
        super.onCleared()
    }

    private data class UriMeta(
        val displayName: String?,
        val sizeBytes: Long,
        val mimeType: String?,
    )

    private fun queryUriMetadata(uri: Uri): UriMeta {
        val mime = appContext.contentResolver.getType(uri)
        var name: String? = null
        var size = -1L
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return UriMeta(displayName = name, sizeBytes = size, mimeType = mime)
    }

    private fun ChatMessage.toUiItem(myUserId: String): ChatMessageUiItem {
        val deleted = syncState == MessageSyncState.DELETED_FOR_EVERYONE
        val fallbackText = when {
            deleted -> "This message was deleted"
            type == MessageType.IMAGE -> body ?: "Photo"
            type == MessageType.VIDEO -> fileName ?: "Video"
            type == MessageType.VOICE -> "Voice note (${formatDurationMs(durationMs ?: 0L)})"
            type == MessageType.FILE -> fileName ?: "Document"
            type == MessageType.STICKER -> body ?: "Sticker"
            else -> body.orEmpty()
        }
        return ChatMessageUiItem(
            source = this,
            clientMessageId = clientMessageId,
            isMine = senderId == myUserId,
            displayText = fallbackText,
            isDeletedTombstone = deleted,
            replyPreview = if (deleted) null else replyPreviewBody,
            syncState = syncState,
        )
    }

    private fun readableError(err: Throwable): String = when (err) {
        is ApiException -> err.message
        else -> err.message ?: "Unable to sync right now."
    }

    companion object {
        const val CATEGORY_FAVORITES = "Favorites"
        const val MAX_FILE_SIZE_BYTES = 209_715_200L
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSec = maxOf(0L, durationMs / 1000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
