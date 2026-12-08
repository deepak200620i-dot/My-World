package com.myworld.core.model

enum class CallType {
    AUDIO,
    VIDEO,
}

enum class CallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    RECONNECTING,
}

enum class CallDisplayMode {
    FULL_SCREEN,
    IN_APP_FLOATING,
    SYSTEM_PIP,
}

data class IceServerConfig(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

data class CallSession(
    val id: String,
    val coupleId: String,
    val callerId: String,
    val calleeId: String,
    val callType: CallType,
    val status: String,
)

data class ActiveCallState(
    val phase: CallPhase = CallPhase.IDLE,
    val session: CallSession? = null,
    val partnerName: String = "Partner",
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val isVideoEnabled: Boolean = false,
    val hasRemoteVideoTrack: Boolean = false,
    val isAudioOnlyFallback: Boolean = false,
    val audioFocusPaused: Boolean = false,
    val displayMode: CallDisplayMode = CallDisplayMode.FULL_SCREEN,
    val fallbackBanner: String? = null,
    val startedElapsedMs: Long = 0L,
    val errorMessage: String? = null,
)

object CallPipPolicy {
    fun shouldEnterSystemPipOnLeave(
        state: ActiveCallState,
        deviceSupportsSystemPip: Boolean,
        isPipPermissionAllowed: Boolean,
    ): Boolean {
        if (!deviceSupportsSystemPip || !isPipPermissionAllowed) return false
        if (state.phase != CallPhase.ACTIVE && state.phase != CallPhase.RECONNECTING) return false
        return (state.isVideoEnabled || state.hasRemoteVideoTrack) && !state.isAudioOnlyFallback
    }

    fun resolvePreferredGameOverlayMode(
        state: ActiveCallState,
        userRequestedFloating: Boolean,
    ): CallDisplayMode {
        if (state.phase == CallPhase.IDLE) return CallDisplayMode.FULL_SCREEN
        if (state.displayMode == CallDisplayMode.SYSTEM_PIP) return CallDisplayMode.SYSTEM_PIP
        return if (userRequestedFloating) CallDisplayMode.IN_APP_FLOATING else state.displayMode
    }
}
