package com.myworld.feature.calling

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.core.content.ContextCompat
import com.myworld.core.common.DispatcherProvider
import com.myworld.core.model.ActiveCallState
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CallDisplayMode
import com.myworld.core.model.CallPhase
import com.myworld.core.model.CallSession
import com.myworld.core.model.CallType
import com.myworld.core.model.IceServerConfig
import com.myworld.core.network.ApiException
import com.myworld.core.network.ChatWebSocketClient
import com.myworld.core.network.CoupleRealtimeEvent
import com.myworld.core.network.MyWorldApiClient
import com.myworld.core.network.SessionRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSink
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class IceCandidateJson(
    val sdpMid: String?,
    val sdpMLineIndex: Int,
    val sdp: String,
)

/**
 * Shared 1:1 WebRTC call controller.
 * Lazily initializes native WebRTC factory only when a call starts/rings, supports audio-only fallback,
 * network-handover ICE restarts, and will be reused by Milestone 8 in-game calling.
 */
@Singleton
class WebRtcCallController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: MyWorldApiClient,
    private val sessionRepository: SessionRepository,
    private val webSocketClient: ChatWebSocketClient,
    private val audioController: CallAudioController,
    private val ringtoneController: CallRingtoneController,
    private val json: Json,
    dispatchers: DispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _callState = MutableStateFlow(ActiveCallState())
    val callState: StateFlow<ActiveCallState> = _callState.asStateFlow()

    private var eglBase: EglBase? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localSink: VideoSink? = null
    private var remoteSink: VideoSink? = null
    private var remoteVideoTrack: VideoTrack? = null
    private var usingFrontCamera = true
    private var isCallerSide = false
    private val pendingRemoteIce = mutableListOf<IceCandidate>()
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        scope.launch {
            webSocketClient.events.collect { event ->
                if (event is CoupleRealtimeEvent.CallSignal) {
                    handleIncomingSignal(event)
                }
            }
        }
    }

    fun getEglContext(): EglBase.Context {
        if (eglBase == null) {
            eglBase = EglBase.create()
        }
        return eglBase!!.eglBaseContext
    }

    fun attachVideoSinks(local: VideoSink?, remote: VideoSink?) {
        localSink?.let { prev -> localVideoTrack?.removeSink(prev) }
        remoteSink?.let { prev -> remoteVideoTrack?.removeSink(prev) }
        localSink = local
        remoteSink = remote
        local?.let { localVideoTrack?.addSink(it) }
        remote?.let { remoteVideoTrack?.addSink(it) }
    }

    fun setDisplayMode(mode: CallDisplayMode) {
        if (_callState.value.phase == CallPhase.IDLE) return
        _callState.update { it.copy(displayMode = mode) }
    }

    fun downgradeToAudioOnly(reason: String = "Switched to voice-only mode") {
        val current = _callState.value
        if (current.phase == CallPhase.IDLE) return
        localVideoTrack?.setEnabled(false)
        runCatching { videoCapturer?.stopCapture() }
        val nextMode = if (current.displayMode == CallDisplayMode.SYSTEM_PIP && !current.hasRemoteVideoTrack) {
            CallDisplayMode.IN_APP_FLOATING
        } else {
            current.displayMode
        }
        _callState.update {
            it.copy(
                isVideoEnabled = false,
                isAudioOnlyFallback = true,
                displayMode = nextMode,
                fallbackBanner = reason,
            )
        }
    }

    fun onMemoryPressure(level: Int) {
        val current = _callState.value
        if (current.phase == CallPhase.IDLE || !current.isVideoEnabled) return
        // ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW (10)
        if (level >= 10) {
            downgradeToAudioOnly("Low memory detected — continuing voice call smoothly")
        }
    }

    fun startOutgoingCall(
        callType: CallType,
        initialDisplayMode: CallDisplayMode = CallDisplayMode.FULL_SCREEN,
    ) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (_callState.value.phase != CallPhase.IDLE) return

        val partner = linked.couple.members.firstOrNull { it.userId != linked.user.id }
        val partnerName = partner?.sharedNickname?.takeIf { it.isNotBlank() }
            ?: partner?.displayName
            ?: "Partner"

        scope.launch {
            ringtoneController.startOutgoingRingback()
            _callState.value = ActiveCallState(
                phase = CallPhase.OUTGOING_RINGING,
                partnerName = partnerName,
                isVideoEnabled = callType == CallType.VIDEO,
                isSpeakerOn = callType == CallType.VIDEO,
                displayMode = initialDisplayMode,
            )
            runCatching { api.startCall(linked.couple.id, callType.name) }
                .onSuccess { resp ->
                    isCallerSide = true
                    val session = resp.session.toDomain()
                    _callState.update { it.copy(session = session) }
                    preparePeerAndTracks(session, resp.iceServers.map { it.toDomain() })
                    ActiveCallForegroundService.start(context, partnerName, withCamera = _callState.value.isVideoEnabled)
                }
                .onFailure { err ->
                    ringtoneController.stopAll()
                    _callState.value = ActiveCallState(
                        phase = CallPhase.IDLE,
                        errorMessage = if (err is ApiException) err.message else "Unable to start call",
                    )
                }
        }
    }

    fun onIncomingPushCall(coupleId: String, callId: String, partnerName: String, callType: CallType) {
        val current = _callState.value
        if (current.phase != CallPhase.IDLE) {
            if (current.session?.id == callId && current.phase == CallPhase.INCOMING_RINGING) {
                return
            }
            return
        }
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (linked.couple.id != coupleId) return
        val safeName = CallNotificationHelper.safePartnerName(partnerName)
        _callState.value = ActiveCallState(
            phase = CallPhase.INCOMING_RINGING,
            session = CallSession(
                id = callId,
                coupleId = coupleId,
                callerId = "",
                calleeId = linked.user.id,
                callType = callType,
                status = "RINGING",
            ),
            partnerName = safeName,
            isVideoEnabled = callType == CallType.VIDEO,
            isSpeakerOn = callType == CallType.VIDEO,
        )
        ringtoneController.startIncomingRingtone()
        CallNotificationHelper.showIncomingNotification(context, safeName, callType == CallType.VIDEO)
    }

    fun acceptIncomingCall() {
        val current = _callState.value
        val session = current.session ?: return
        if (current.phase != CallPhase.INCOMING_RINGING) return
        ringtoneController.stopAll()
        CallNotificationHelper.dismiss(context)

        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            _callState.update {
                it.copy(errorMessage = "Allow microphone permission to answer the call")
            }
            return
        }

        val canUseVideo = current.isVideoEnabled && hasPermission(Manifest.permission.CAMERA)
        val fallbackNote = if (current.isVideoEnabled && !canUseVideo) {
            "Camera permission denied — continuing voice call"
        } else {
            null
        }

        scope.launch {
            _callState.update {
                it.copy(
                    phase = CallPhase.CONNECTING,
                    isVideoEnabled = canUseVideo,
                    isAudioOnlyFallback = current.isVideoEnabled && !canUseVideo,
                    fallbackBanner = fallbackNote,
                    errorMessage = null,
                )
            }
            runCatching { api.answerCall(session.coupleId, session.id) }
                .onSuccess { resp ->
                    isCallerSide = false
                    val activeSession = resp.session.toDomain().let { serverSession ->
                        if (canUseVideo) serverSession else serverSession.copy(callType = CallType.AUDIO)
                    }
                    _callState.update { it.copy(session = activeSession) }
                    preparePeerAndTracks(activeSession, resp.iceServers.map { it.toDomain() })
                    ActiveCallForegroundService.start(
                        context,
                        _callState.value.partnerName,
                        withCamera = canUseVideo,
                    )
                }
                .onFailure { err ->
                    cleanupCallState(
                        error = if (err is ApiException) err.message else "Failed to answer call",
                    )
                }
        }
    }

    fun rejectIncomingCall() {
        val session = _callState.value.session ?: return
        CallNotificationHelper.dismiss(context)
        scope.launch {
            runCatching { api.rejectCall(session.coupleId, session.id) }
            cleanupCallState()
        }
    }

    fun endActiveCall() {
        val session = _callState.value.session
        scope.launch {
            if (session != null) {
                runCatching { api.endCall(session.coupleId, session.id, "HANGUP") }
            }
            cleanupCallState()
        }
    }

    fun toggleMute() {
        val next = !_callState.value.isMuted
        localAudioTrack?.setEnabled(!next)
        _callState.update { it.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !_callState.value.isSpeakerOn
        audioController.setSpeakerphone(next)
        _callState.update { it.copy(isSpeakerOn = next) }
    }

    fun toggleCamera() {
        val current = _callState.value
        val next = !current.isVideoEnabled
        if (next && !hasPermission(Manifest.permission.CAMERA)) {
            _callState.update { it.copy(isAudioOnlyFallback = true, errorMessage = "Camera permission required for video") }
            return
        }
        if (next) {
            if (videoCapturer != null) {
                runCatching { videoCapturer?.startCapture(640, 480, 24) }
            } else if (peerConnection != null) {
                startCameraCapture(peerConnection!!)
            }
            localVideoTrack?.setEnabled(true)
        } else {
            localVideoTrack?.setEnabled(false)
            runCatching { videoCapturer?.stopCapture() }
        }
        _callState.update {
            it.copy(
                isVideoEnabled = next,
                isAudioOnlyFallback = !next,
                fallbackBanner = if (!next) "Camera paused — audio continues" else null,
            )
        }
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                usingFrontCamera = isFrontCamera
            }
            override fun onCameraSwitchError(errorDescription: String?) = Unit
        })
    }

    private suspend fun handleIncomingSignal(event: CoupleRealtimeEvent.CallSignal) {
        val linked = sessionRepository.state.value as? AppSessionState.Linked ?: return
        if (event.fromUserId == linked.user.id) return

        when (event.signalType) {
            "RING" -> {
                if (_callState.value.phase == CallPhase.IDLE) {
                    val partner = linked.couple.members.firstOrNull { it.userId == event.fromUserId }
                    val partnerName = partner?.sharedNickname?.takeIf { it.isNotBlank() }
                        ?: partner?.displayName
                        ?: "Partner"
                    val type = runCatching { CallType.valueOf(event.callType) }.getOrDefault(CallType.AUDIO)
                    onIncomingPushCall(linked.couple.id, event.callId, partnerName, type)
                }
            }
            "ACCEPT" -> {
                if (_callState.value.session?.id == event.callId && isCallerSide) {
                    ringtoneController.stopAll()
                    _callState.update { it.copy(phase = CallPhase.CONNECTING) }
                    createAndSendOffer()
                }
            }
            "REJECT", "END" -> {
                if (_callState.value.session?.id == event.callId) {
                    cleanupCallState()
                }
            }
            "OFFER" -> {
                val sdp = event.payload ?: return
                if (_callState.value.session?.id != event.callId) return
                val pc = peerConnection ?: return
                pc.setRemoteDescription(
                    simpleSdpObserver {
                        flushPendingIce(pc)
                        createAndSendAnswer(pc)
                    },
                    SessionDescription(SessionDescription.Type.OFFER, sdp),
                )
            }
            "ANSWER" -> {
                val sdp = event.payload ?: return
                if (_callState.value.session?.id != event.callId) return
                val pc = peerConnection ?: return
                pc.setRemoteDescription(
                    simpleSdpObserver { flushPendingIce(pc) },
                    SessionDescription(SessionDescription.Type.ANSWER, sdp),
                )
            }
            "ICE" -> {
                val raw = event.payload ?: return
                val parsed = runCatching { json.decodeFromString<IceCandidateJson>(raw) }.getOrNull() ?: return
                val candidate = IceCandidate(parsed.sdpMid, parsed.sdpMLineIndex, parsed.sdp)
                val pc = peerConnection
                if (pc != null && pc.remoteDescription != null) {
                    pc.addIceCandidate(candidate)
                } else {
                    pendingRemoteIce.add(candidate)
                }
            }
        }
    }

    private fun preparePeerAndTracks(session: CallSession, iceConfigs: List<IceServerConfig>) {
        ensureFactoryInitialized()
        val f = factory ?: return

        audioController.acquire(speakerDefault = session.callType == CallType.VIDEO) { paused ->
            localAudioTrack?.setEnabled(!paused && !_callState.value.isMuted)
            _callState.update { it.copy(audioFocusPaused = paused) }
        }

        val rtcServers = iceConfigs.map { cfg ->
            val builder = PeerConnection.IceServer.builder(cfg.urls)
            if (!cfg.username.isNullOrBlank() && !cfg.credential.isNullOrBlank()) {
                builder.setUsername(cfg.username).setPassword(cfg.credential)
            }
            builder.createIceServer()
        }

        val rtcConfig = PeerConnection.RTCConfiguration(rtcServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = f.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onIceCandidate(candidate: IceCandidate?) {
                    candidate ?: return
                    val payload = json.encodeToString(
                        IceCandidateJson(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp),
                    )
                    sendSignal(session.coupleId, session.id, "ICE", payload)
                }

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    when (newState) {
                        PeerConnection.IceConnectionState.CONNECTED,
                        PeerConnection.IceConnectionState.COMPLETED,
                        -> {
                            ringtoneController.stopAll()
                            _callState.update {
                                it.copy(
                                    phase = CallPhase.ACTIVE,
                                    startedElapsedMs = if (it.startedElapsedMs == 0L) System.currentTimeMillis() else it.startedElapsedMs,
                                )
                            }
                        }
                        PeerConnection.IceConnectionState.DISCONNECTED ->
                            _callState.update { it.copy(phase = CallPhase.RECONNECTING) }
                        PeerConnection.IceConnectionState.FAILED ->
                            if (isCallerSide) triggerIceRestart()
                        else -> Unit
                    }
                }

                override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                    val track = receiver?.track() as? VideoTrack ?: return
                    remoteVideoTrack = track
                    remoteSink?.let { track.addSink(it) }
                    _callState.update { it.copy(hasRemoteVideoTrack = true) }
                }

                override fun onSignalingChange(p0: PeerConnection.SignalingState?) = Unit
                override fun onIceConnectionReceivingChange(p0: Boolean) = Unit
                override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) = Unit
                override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) = Unit
                override fun onAddStream(p0: MediaStream?) = Unit
                override fun onRemoveStream(p0: MediaStream?) = Unit
                override fun onDataChannel(p0: DataChannel?) = Unit
                override fun onRenegotiationNeeded() = Unit
            },
        ) ?: return

        peerConnection = pc

        if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
            val aSrc = f.createAudioSource(MediaConstraints())
            val aTrack = f.createAudioTrack("myworld-audio", aSrc)
            audioSource = aSrc
            localAudioTrack = aTrack
            pc.addTrack(aTrack, listOf("myworld-stream"))
        }

        if (session.callType == CallType.VIDEO && hasPermission(Manifest.permission.CAMERA)) {
            startCameraCapture(pc)
        } else if (session.callType == CallType.VIDEO) {
            _callState.update { it.copy(isVideoEnabled = false, isAudioOnlyFallback = true) }
        }

        registerHandoverCallback()
    }

    private fun startCameraCapture(pc: PeerConnection) {
        val f = factory ?: return
        val enumerator = Camera2Enumerator(context)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
        if (deviceName == null) {
            _callState.update { it.copy(isVideoEnabled = false, isAudioOnlyFallback = true) }
            return
        }
        val capturer = enumerator.createCapturer(deviceName, null)
        if (capturer == null) {
            downgradeToAudioOnly("Camera unavailable — switched to audio-only")
            return
        }
        runCatching {
            val helper = SurfaceTextureHelper.create("MyWorldCaptureThread", getEglContext())
            val vSrc = f.createVideoSource(capturer.isScreencast)
            capturer.initialize(helper, context, vSrc.capturerObserver)
            // Capped resolution/fps to stay smooth on low-RAM/low-CPU devices and reduce TURN bandwidth.
            capturer.startCapture(640, 480, 24)

            val vTrack = f.createVideoTrack("myworld-video", vSrc)
            localSink?.let { vTrack.addSink(it) }
            pc.addTrack(vTrack, listOf("myworld-stream"))

            videoCapturer = capturer
            surfaceTextureHelper = helper
            videoSource = vSrc
            localVideoTrack = vTrack
        }.onFailure {
            downgradeToAudioOnly("Camera could not start — continuing voice call")
        }
    }

    private fun createAndSendOffer(iceRestart: Boolean = false) {
        val session = _callState.value.session ?: return
        val pc = peerConnection ?: return
        val constraints = MediaConstraints().apply {
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(
            simpleSdpObserver { sdp ->
                sdp ?: return@simpleSdpObserver
                pc.setLocalDescription(simpleSdpObserver {}, sdp)
                sendSignal(session.coupleId, session.id, "OFFER", sdp.description)
            },
            constraints,
        )
    }

    private fun createAndSendAnswer(pc: PeerConnection) {
        val session = _callState.value.session ?: return
        pc.createAnswer(
            simpleSdpObserver { sdp ->
                sdp ?: return@simpleSdpObserver
                pc.setLocalDescription(simpleSdpObserver {}, sdp)
                sendSignal(session.coupleId, session.id, "ANSWER", sdp.description)
            },
            MediaConstraints(),
        )
    }

    private fun triggerIceRestart() {
        if (!isCallerSide) return
        _callState.update { it.copy(phase = CallPhase.RECONNECTING) }
        createAndSendOffer(iceRestart = true)
    }

    private fun flushPendingIce(pc: PeerConnection) {
        pendingRemoteIce.forEach { pc.addIceCandidate(it) }
        pendingRemoteIce.clear()
    }

    private fun sendSignal(coupleId: String, callId: String, signalType: String, payload: String?) {
        val sentOverWs = webSocketClient.sendCallSignal(coupleId, callId, signalType, payload)
        if (!sentOverWs) {
            scope.launch {
                runCatching { api.relayCallSignal(coupleId, callId, signalType, payload) }
            }
        }
    }

    private fun registerHandoverCallback() {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
        unregisterHandoverCallback()
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (_callState.value.phase in setOf(CallPhase.ACTIVE, CallPhase.RECONNECTING) && isCallerSide) {
                    triggerIceRestart()
                }
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching {
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        }
    }

    private fun unregisterHandoverCallback() {
        val cb = networkCallback ?: return
        val cm = context.getSystemService(ConnectivityManager::class.java)
        runCatching { cm?.unregisterNetworkCallback(cb) }
        networkCallback = null
    }

    private fun ensureFactoryInitialized() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions(),
        )
        val egl = getEglContext()
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl))
            .createPeerConnectionFactory()
    }

    private fun cleanupCallState(error: String? = null) {
        ringtoneController.stopAll()
        CallNotificationHelper.dismiss(context)
        unregisterHandoverCallback()
        audioController.release()
        ActiveCallForegroundService.stop(context)
        pendingRemoteIce.clear()

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        remoteVideoTrack = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        isCallerSide = false

        _callState.value = ActiveCallState(phase = CallPhase.IDLE, errorMessage = error)
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun simpleSdpObserver(onCreated: (SessionDescription?) -> Unit) = object : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) = onCreated(sdp)
        override fun onSetSuccess() = onCreated(null)
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
