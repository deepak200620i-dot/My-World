package com.myworld.feature.auth

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.CreatedInvite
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
data class AuthLinkingUiState(
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val latestInvite: CreatedInvite? = null,
    val joinCodeInput: String = "",
)

@HiltViewModel
class AuthLinkingViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val googleIdTokenRequester: GoogleIdTokenRequester,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthLinkingUiState())
    val uiState: StateFlow<AuthLinkingUiState> = _uiState.asStateFlow()

    fun signInWithGoogle(activityContext: Context) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            val idTokenResult = googleIdTokenRequester.requestIdToken(activityContext)
            idTokenResult.fold(
                onSuccess = { idToken ->
                    runCatching { sessionRepository.signInWithGoogle(idToken) }
                        .onSuccess {
                            _uiState.update { it.copy(isBusy = false) }
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                        }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                },
            )
        }
    }

    fun createSpaceAndInvite() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching {
                val space = sessionRepository.createCoupleSpace()
                sessionRepository.createInvite(space.id)
            }.onSuccess { invite ->
                _uiState.update { it.copy(isBusy = false, latestInvite = invite) }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
            }
        }
    }

    fun regenerateInvite(coupleId: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { sessionRepository.createInvite(coupleId) }
                .onSuccess { invite ->
                    _uiState.update { it.copy(isBusy = false, latestInvite = invite) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun revokeInvite(coupleId: String, inviteId: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { sessionRepository.revokeInvite(coupleId, inviteId) }
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, latestInvite = null) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun onJoinCodeChanged(value: String) {
        _uiState.update { it.copy(joinCodeInput = value.uppercase().take(16), errorMessage = null) }
    }

    fun joinWithCode() {
        val code = _uiState.value.joinCodeInput.trim()
        if (code.length < 8 || _uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { sessionRepository.joinCouple(code) }
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false, joinCodeInput = "") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun refreshCoupleStatus() {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            runCatching { sessionRepository.refreshCoupleState() }
                .onSuccess { _uiState.update { it.copy(isBusy = false) } }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false, errorMessage = readableError(err)) }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorMessage = null) }
            sessionRepository.signOut()
            _uiState.update { AuthLinkingUiState() }
        }
    }

    private fun readableError(err: Throwable): String = when (err) {
        is ApiException -> err.message
        else -> err.message ?: "Something went wrong. Please try again."
    }
}
