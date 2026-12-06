package com.myworld.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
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
data class SettingsUiState(
    val displayNameInput: String = "",
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val confirmUnlinkOpen: Boolean = false,
    val confirmDeleteAccountOpen: Boolean = false,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        val current = sessionRepository.state.value
        if (current is AppSessionState.Linked) {
            _uiState.update { it.copy(displayNameInput = current.user.displayName) }
        }
    }

    fun onDisplayNameChanged(value: String) {
        _uiState.update { it.copy(displayNameInput = value.take(80), statusMessage = null, errorMessage = null) }
    }

    fun saveDisplayName() {
        val name = _uiState.value.displayNameInput.trim()
        if (name.isEmpty() || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
            runCatching { sessionRepository.updateDisplayName(name) }
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            displayNameInput = updated.displayName,
                            statusMessage = "Profile updated",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun setUnlinkDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(confirmUnlinkOpen = visible) }
    }

    fun setDeleteAccountDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(confirmDeleteAccountOpen = visible) }
    }

    fun confirmUnlink(coupleId: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, confirmUnlinkOpen = false, errorMessage = null) }
            runCatching { sessionRepository.unlinkCouple(coupleId) }
                .onSuccess { _uiState.update { it.copy(isBusy = false) } }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun signOut() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            sessionRepository.signOut()
        }
    }

    fun confirmDeleteAccount() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, confirmDeleteAccountOpen = false, errorMessage = null) }
            runCatching { sessionRepository.deleteAccount() }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    private fun readableError(err: Throwable): String = when (err) {
        is ApiException -> err.message
        else -> err.message ?: "Action failed. Please try again."
    }
}
