package com.myworld.feature.chat

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.SharedChatThemeId
import com.myworld.core.model.UpdateCoupleSettingsInput
import com.myworld.core.network.ApiException
import com.myworld.core.network.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class ChatCustomizationUiState(
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
    val themePickerOpen: Boolean = false,
    val nicknameDialogOpen: Boolean = false,
    val myNicknameInput: String = "",
    val partnerNicknameInput: String = "",
)

@HiltViewModel
class ChatCustomizationViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    private val _uiState = MutableStateFlow(ChatCustomizationUiState())
    val uiState: StateFlow<ChatCustomizationUiState> = _uiState.asStateFlow()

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

    private fun readableError(err: Throwable): String = when (err) {
        is ApiException -> err.message
        else -> err.message ?: "Unable to sync settings."
    }
}
