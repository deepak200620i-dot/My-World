package com.myworld.app

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.core.model.ActiveCallState
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CallPhase
import com.myworld.core.model.CallType
import com.myworld.core.network.ChatRepository
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.CoupleRealtimeEvent
import com.myworld.core.network.GameRepository
import com.myworld.core.network.MoodRepository
import com.myworld.core.network.MyWorldApiClient
import com.myworld.core.network.SessionRepository
import com.myworld.core.network.TogetherRepository
import com.myworld.core.notifications.InAppSoundEffectPlayer
import com.myworld.core.notifications.MyWorldNotificationChannels
import com.myworld.core.notifications.NotificationDiagnostics
import com.myworld.feature.calling.WebRtcCallController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SessionViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionRepository: SessionRepository,
    private val chatRepository: ChatRepository,
    private val moodRepository: MoodRepository,
    private val togetherRepository: TogetherRepository,
    private val gameRepository: GameRepository,
    private val apiClient: MyWorldApiClient,
    private val webSocketClient: ChatWebSocketClient,
    private val notificationDiagnostics: NotificationDiagnostics,
    private val soundEffectPlayer: InAppSoundEffectPlayer,
    val callController: WebRtcCallController,
) : ViewModel() {

    val sessionState: StateFlow<AppSessionState> = sessionRepository.state
    val callState: StateFlow<ActiveCallState> = callController.callState
    private var isForeground = false

    private val processObserver = object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
            isForeground = true
            onForegroundOrSessionChanged(sessionRepository.state.value)
        }

        override fun onStop(owner: LifecycleOwner) {
            isForeground = false
            // Keep WebSocket alive ONLY during an active call; stop immediately otherwise.
            if (callController.callState.value.phase == CallPhase.IDLE) {
                webSocketClient.stop()
            }
        }
    }

    init {
        MyWorldNotificationChannels.ensureCreated(context)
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
            webSocketClient.events.collect { event ->
                val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return@collect
                val partner = linked.couple.members.firstOrNull { it.userId != linked.user.id }
                val partnerName = partner?.sharedNickname?.takeIf { it.isNotBlank() }
                    ?: partner?.displayName
                    ?: "Partner"

                when (event) {
                    is CoupleRealtimeEvent.MessageCreated -> {
                        chatRepository.handleRealtimeEvent(linked.couple.id, linked.user.id, event)
                        if (event.message.senderId != linked.user.id) {
                            soundEffectPlayer.playMessageChime()
                            val preview = event.message.body?.takeIf { it.isNotBlank() }
                                ?: when (event.message.messageType) {
                                    "STICKER", "GIF" -> "Sent you a ${event.message.messageType.lowercase()}"
                                    "VOICE_NOTE" -> "Sent you a voice note"
                                    else -> "Sent you a message"
                                }
                            soundEffectPlayer.postLocalAlert(
                                notificationId = 2001,
                                channelId = MyWorldNotificationChannels.MESSAGES,
                                title = partnerName,
                                body = preview.take(120),
                                openTab = "chat",
                            )
                        }
                    }
                    is CoupleRealtimeEvent.MessageReceipt,
                    is CoupleRealtimeEvent.MessageDeleted,
                    -> chatRepository.handleRealtimeEvent(linked.couple.id, linked.user.id, event)
                    CoupleRealtimeEvent.CoupleSettingsUpdated ->
                        runCatching { sessionRepository.refreshCoupleState() }
                    CoupleRealtimeEvent.MoodUpdated -> {
                        runCatching { moodRepository.refreshMoods(linked.couple.id) }
                        soundEffectPlayer.playAlertChime()
                        soundEffectPlayer.postLocalAlert(
                            notificationId = 2002,
                            channelId = MyWorldNotificationChannels.MOOD,
                            title = "$partnerName updated their mood",
                            body = "Open Home to check in on how they're feeling",
                            openTab = "home",
                        )
                    }
                    CoupleRealtimeEvent.CalendarChanged,
                    CoupleRealtimeEvent.VirtualDateChanged,
                    -> {
                        runCatching { togetherRepository.refreshAll(linked.couple.id) }
                        soundEffectPlayer.playAlertChime()
                    }
                    is CoupleRealtimeEvent.GameStateUpdated -> {
                        runCatching { gameRepository.onRealtimeSessionUpdated(event.session) }
                        if (event.session.status == "IN_PROGRESS" && event.session.currentTurnUserId == linked.user.id) {
                            soundEffectPlayer.playAlertChime()
                            soundEffectPlayer.postLocalAlert(
                                notificationId = 2003,
                                channelId = MyWorldNotificationChannels.GAMES,
                                title = "Your turn in ${event.session.gameType.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }}",
                                body = "$partnerName just made a move",
                                openTab = "games",
                            )
                        }
                    }
                    is CoupleRealtimeEvent.TypingState,
                    is CoupleRealtimeEvent.CallSignal,
                    -> Unit
                }
            }
        }
    }

    private fun onForegroundOrSessionChanged(state: AppSessionState) {
        if (!isForeground || state !is AppSessionState.Linked) {
            if (callController.callState.value.phase == CallPhase.IDLE) {
                webSocketClient.stop()
            }
            return
        }
        webSocketClient.startForeground(state.couple.id)
        viewModelScope.launch {
            runCatching { chatRepository.flushAllPendingOutbox() }
            runCatching { chatRepository.syncForward(state.couple.id, state.user.id) }
            runCatching { notificationDiagnostics.syncFcmTokenIfConfigured() }
            // Check if partner initiated an incoming ring while app was woken from background.
            if (callController.callState.value.phase == CallPhase.IDLE) {
                runCatching { apiClient.getActiveCall(state.couple.id) }.getOrNull()?.let { active ->
                    if (active.session.status == "RINGING" && active.session.calleeId == state.user.id) {
                        val partner = state.couple.members.firstOrNull { it.userId == active.session.callerId }
                        val name = partner?.sharedNickname?.takeIf { it.isNotBlank() }
                            ?: partner?.displayName
                            ?: "Partner"
                        val type = runCatching { CallType.valueOf(active.session.callType) }.getOrDefault(CallType.AUDIO)
                        callController.onIncomingPushCall(state.couple.id, active.session.id, name, type)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        ProcessLifecycleOwner.get().lifecycle.removeObserver(processObserver)
        webSocketClient.stop()
        super.onCleared()
    }
}
