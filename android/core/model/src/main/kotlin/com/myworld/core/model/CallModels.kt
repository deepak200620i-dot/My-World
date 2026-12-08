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
    val isAudioOnlyFallback: Boolean = false,
    val audioFocusPaused: Boolean = false,
    val startedElapsedMs: Long = 0L,
    val errorMessage: String? = null,
)
