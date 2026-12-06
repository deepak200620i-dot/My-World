package com.myworld.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
import com.myworld.core.network.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state

    init {
        viewModelScope.launch {
            sessionRepository.bootstrapSession()
        }
    }
}
