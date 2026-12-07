package com.myworld.app

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.AppSessionState
import com.myworld.core.network.ChatRepository
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.CoupleRealtimeEvent
import com.myworld.core.network.MoodRepository
import com.myworld.core.network.SessionRepository
import com.myworld.core.notifications.NotificationDiagnostics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val chatRepository: ChatRepository,
    private val moodRepository: MoodRepository,
    private val webSocketClient: ChatWebSocketClient,
    private val notificationDiagnostics: NotificationDiagnostics,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state
    private var isForeground = false

    private val processObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            isForeground = true
            onForegroundOrSessionChanged(sessionRepository.state.value)
        }

        override fun onStop(owner: LifecycleOwner) {
            isForeground = false
            webSocketClient.stop()
        }
    }

    init {
        ProcessLifecycleOwner.get().lifecycle.addObserver(processObserver)

        viewModelScope.launch {
            sessionRepository.bootstrapSession()
        }

        viewModelScope.launch {
            sessionRepository.state.collectLatest { state ->
                onForegroundOrSessionChanged(state)
            }
        }

        viewModelScope.launch {
            webSocketClient.events.collectLatest { event ->
                val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return@collectLatest
                when (event) {
                    is CoupleRealtimeEvent.MessageCreated,
                    is CoupleRealtimeEvent.MessageReceipt,
                    is CoupleRealtimeEvent.MessageDeleted,
                    -> chatRepository.handleRealtimeEvent(linked.couple.id, linked.user.id, event)
                    CoupleRealtimeEvent.CoupleSettingsUpdated ->
                        runCatching { sessionRepository.refreshCoupleState() }
                    CoupleRealtimeEvent.MoodUpdated ->
                        runCatching { moodRepository.refreshMoods(linked.couple.id) }
                    is CoupleRealtimeEvent.TypingState -> Unit
                }
            }
        }
    }

    private fun onForegroundOrSessionChanged(state: AppSessionState) {
        if (!isForeground || state !is AppSessionState.Linked) {
            webSocketClient.stop()
            return
        }
        webSocketClient.startForeground(state.couple.id)
        viewModelScope.launch {
            runCatching { chatRepository.flushAllPendingOutbox() }
            runCatching { chatRepository.syncForward(state.couple.id, state.user.id) }
            runCatching { notificationDiagnostics.syncFcmTokenIfConfigured() }
        }
    }

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        webSocketClient.stop()
        super.onCleared()
    }
}
