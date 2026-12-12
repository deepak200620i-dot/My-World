package com.myworld.feature.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.NotificationPreference
import com.myworld.core.network.ApiException
import com.myworld.core.network.ChatRepository
import com.myworld.core.network.MyWorldApiClient
import com.myworld.core.network.SessionRepository
import com.myworld.core.notifications.NotificationDiagnostics
import com.myworld.core.notifications.NotificationDiagnosticsSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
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
    val notificationPrefs: List<NotificationPreference> = emptyList(),
    val diagnostics: NotificationDiagnosticsSnapshot? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val apiClient: MyWorldApiClient,
    private val chatRepository: ChatRepository,
    private val notificationDiagnostics: NotificationDiagnostics,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    val lastSyncEpochMs: StateFlow<Long?> = sessionRepository.state
        .flatMapLatest { session ->
            if (session is AppSessionState.Linked) {
                chatRepository.observeLastSyncEpochMs(session.couple.id)
            } else {
                flowOf(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        val current = sessionRepository.state.value
        if (current is AppSessionState.Linked) {
            _uiState.update { it.copy(displayNameInput = current.user.displayName) }
        }
        refreshDiagnosticsAndPreferences()
    }

    fun refreshDiagnosticsAndPreferences() {
        val diag = notificationDiagnostics.inspect()
        _uiState.update { it.copy(diagnostics = diag) }
        viewModelScope.launch {
            runCatching { apiClient.getNotificationPreferences().map { it.toDomain() } }
                .onSuccess { prefs -> _uiState.update { it.copy(notificationPrefs = prefs) } }
        }
    }

    fun onDisplayNameChanged(value: String) {
        _uiState.update { it.copy(displayNameInput = value.take(80), statusMessage = null, errorMessage = null) }
    }

    fun sendTestNotification() {
        val posted = notificationDiagnostics.sendTestNotification()
        _uiState.update {
            if (posted) {
                it.copy(statusMessage = "Test sound & notification sent!", errorMessage = null)
            } else {
                it.copy(
                    statusMessage = "Played chime; enable notification permission for heads-up banners.",
                    errorMessage = null,
                )
            }
        }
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

    fun toggleReadReceipts(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { sessionRepository.updatePrivacySettings(readReceiptsEnabled = enabled) }
                .onSuccess { _uiState.update { it.copy(isBusy = false, statusMessage = "Privacy updated") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) } }
        }
    }

    fun toggleTypingIndicators(enabled: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { sessionRepository.updatePrivacySettings(typingIndicatorsEnabled = enabled) }
                .onSuccess { _uiState.update { it.copy(isBusy = false, statusMessage = "Privacy updated") } }
                .onFailure { err -> _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) } }
        }
    }

    fun toggleMessageNotifications(pref: NotificationPreference, enabled: Boolean) {
        viewModelScope.launch {
            val updated = pref.copy(enabled = enabled)
            runCatching { apiClient.updateNotificationPreference(updated).toDomain() }
                .onSuccess { saved ->
                    _uiState.update { state ->
                        state.copy(
                            notificationPrefs = state.notificationPrefs.map {
                                if (it.category == saved.category) saved else it
                            },
                        )
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = readableError(err)) } }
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
