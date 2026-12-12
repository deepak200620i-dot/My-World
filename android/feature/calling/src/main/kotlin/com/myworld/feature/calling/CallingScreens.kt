package com.myworld.feature.calling

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.myworld.core.designsystem.components.PartnerAvatar
import com.myworld.core.model.ActiveCallState
import com.myworld.core.model.CallDisplayMode
import com.myworld.core.model.CallPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.webrtc.EglBase
import org.webrtc.SurfaceViewRenderer
import kotlin.math.roundToInt

@Composable
fun ActiveCallOverlay(
    callState: ActiveCallState,
    eglContextProvider: () -> EglBase.Context,
    onAttachSinks: (local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onMinimizeToFloating: () -> Unit = {},
    onExpandFromFloating: () -> Unit = {},
    onEnterSystemPip: () -> Unit = {},
    supportsSystemPip: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var elapsedSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(callState.phase, callState.startedElapsedMs) {
        if (callState.phase == CallPhase.ACTIVE && callState.startedElapsedMs > 0L) {
            while (isActive) {
                elapsedSec = maxOf(0L, (System.currentTimeMillis() - callState.startedElapsedMs) / 1000L)
                delay(1_000L)
            }
        } else {
            elapsedSec = 0L
        }
    }

    val effectiveMode = if (callState.phase == CallPhase.INCOMING_RINGING) {
        CallDisplayMode.FULL_SCREEN
    } else {
        callState.displayMode
    }

    when (effectiveMode) {
        CallDisplayMode.SYSTEM_PIP -> SystemPipCallContent(
            callState = callState,
            elapsedSec = elapsedSec,
            eglContextProvider = eglContextProvider,
            onAttachSinks = onAttachSinks,
            modifier = modifier,
        )

        CallDisplayMode.IN_APP_FLOATING -> InAppFloatingCallBubble(
            callState = callState,
            elapsedSec = elapsedSec,
            eglContextProvider = eglContextProvider,
            onAttachSinks = onAttachSinks,
            onToggleMute = onToggleMute,
            onExpand = onExpandFromFloating,
            onEnterSystemPip = onEnterSystemPip,
            supportsSystemPip = supportsSystemPip,
            onEnd = onEnd,
            modifier = modifier,
        )

        CallDisplayMode.FULL_SCREEN -> FullScreenCallOverlay(
            callState = callState,
            elapsedSec = elapsedSec,
            eglContextProvider = eglContextProvider,
            onAttachSinks = onAttachSinks,
            onAccept = onAccept,
            onReject = onReject,
            onEnd = onEnd,
            onToggleMute = onToggleMute,
            onToggleSpeaker = onToggleSpeaker,
            onToggleCamera = onToggleCamera,
            onSwitchCamera = onSwitchCamera,
            onMinimizeToFloating = onMinimizeToFloating,
            onEnterSystemPip = onEnterSystemPip,
            supportsSystemPip = supportsSystemPip,
            modifier = modifier,
        )
    }
}

@Composable
private fun SystemPipCallContent(
    callState: ActiveCallState,
    elapsedSec: Long,
    eglContextProvider: () -> EglBase.Context,
    onAttachSinks: (local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize(), color = Color(0xFF141118)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if ((callState.isVideoEnabled || callState.hasRemoteVideoTrack) && !callState.isAudioOnlyFallback) {
                val eglCtx = remember { eglContextProvider() }
                val remoteRenderer = remember { mutableListOf<SurfaceViewRenderer>() }
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(eglCtx, null)
                            setEnableHardwareScaler(true)
                            remoteRenderer.add(this)
                            onAttachSinks(null, this)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                DisposableEffect(Unit) {
                    onDispose {
                        onAttachSinks(null, null)
                        remoteRenderer.forEach { runCatching { it.release() } }
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PartnerAvatar(
                        displayName = callState.partnerName,
                        imageUrl = null,
                        backgroundColor = MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                        size = 48.dp,
                    )
                    Text(
                        text = "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun InAppFloatingCallBubble(
    callState: ActiveCallState,
    elapsedSec: Long,
    eglContextProvider: () -> EglBase.Context,
    onAttachSinks: (local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) -> Unit,
    onToggleMute: () -> Unit,
    onExpand: () -> Unit,
    onEnterSystemPip: () -> Unit,
    supportsSystemPip: Boolean,
    onEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var offsetX by remember { mutableFloatStateOf(24f) }
    var offsetY by remember { mutableFloatStateOf(96f) }

    Box(modifier = modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .width(172.dp)
                .shadow(12.dp, RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, 650f)
                        offsetY = (offsetY + dragAmount.y).coerceIn(0f, 1400f)
                    }
                },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xEE1C1824),
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val showVideo = (callState.isVideoEnabled || callState.hasRemoteVideoTrack) &&
                    !callState.isAudioOnlyFallback &&
                    callState.phase == CallPhase.ACTIVE

                if (showVideo) {
                    val eglCtx = remember { eglContextProvider() }
                    val remoteRenderer = remember { mutableListOf<SurfaceViewRenderer>() }
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(eglCtx, null)
                                setEnableHardwareScaler(true)
                                setZOrderMediaOverlay(true)
                                remoteRenderer.add(this)
                                onAttachSinks(null, this)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    DisposableEffect(Unit) {
                        onDispose {
                            onAttachSinks(null, null)
                            remoteRenderer.forEach { runCatching { it.release() } }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PartnerAvatar(
                            displayName = callState.partnerName,
                            imageUrl = null,
                            backgroundColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            size = 34.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = callState.partnerName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatCallStatus(callState, elapsedSec),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleMute) {
                        Icon(
                            imageVector = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = if (callState.isMuted) "Unmute" else "Mute",
                            tint = if (callState.isMuted) Color(0xFFFFB4AB) else Color.White,
                        )
                    }
                    IconButton(onClick = onExpand) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Expand",
                            tint = Color.White,
                        )
                    }
                    if (supportsSystemPip && (callState.isVideoEnabled || callState.hasRemoteVideoTrack) && !callState.isAudioOnlyFallback) {
                        IconButton(onClick = onEnterSystemPip) {
                            Icon(
                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "Picture in picture",
                                tint = Color.White,
                            )
                        }
                    }
                    IconButton(onClick = onEnd) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "End call",
                            tint = Color(0xFFFF6B6B),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullScreenCallOverlay(
    callState: ActiveCallState,
    elapsedSec: Long,
    eglContextProvider: () -> EglBase.Context,
    onAttachSinks: (local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onMinimizeToFloating: () -> Unit,
    onEnterSystemPip: () -> Unit,
    supportsSystemPip: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF140D16),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF2B1528), Color(0xFF19101D), Color(0xFF100B13)),
                    ),
                ),
        ) {
            if (callState.isVideoEnabled && callState.phase == CallPhase.ACTIVE && !callState.isAudioOnlyFallback) {
                val eglCtx = remember { eglContextProvider() }
                val remoteRenderer = remember { mutableListOf<SurfaceViewRenderer>() }
                val localRenderer = remember { mutableListOf<SurfaceViewRenderer>() }

                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(eglCtx, null)
                            setEnableHardwareScaler(true)
                            remoteRenderer.add(this)
                            onAttachSinks(localRenderer.firstOrNull(), this)
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).apply {
                            init(eglCtx, null)
                            setMirror(true)
                            setZOrderMediaOverlay(true)
                            localRenderer.add(this)
                            onAttachSinks(this, remoteRenderer.firstOrNull())
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(width = 110.dp, height = 150.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )

                DisposableEffect(Unit) {
                    onDispose {
                        onAttachSinks(null, null)
                        localRenderer.forEach { runCatching { it.release() } }
                        remoteRenderer.forEach { runCatching { it.release() } }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (callState.phase != CallPhase.INCOMING_RINGING) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(onClick = onMinimizeToFloating) {
                                Text("Float / Play Games", color = Color.White)
                            }
                            if (supportsSystemPip && (callState.isVideoEnabled || callState.hasRemoteVideoTrack) && !callState.isAudioOnlyFallback) {
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(onClick = onEnterSystemPip) {
                                    Text("PiP", color = Color.White)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    if (!callState.isVideoEnabled || callState.phase != CallPhase.ACTIVE || callState.isAudioOnlyFallback) {
                        PartnerAvatar(
                            displayName = callState.partnerName,
                            imageUrl = null,
                            backgroundColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            size = 96.dp,
                            isActivePulse = callState.phase in setOf(
                                CallPhase.INCOMING_RINGING,
                                CallPhase.OUTGOING_RINGING,
                                CallPhase.CONNECTING,
                            ),
                        )
                    }
                    Text(
                        text = callState.partnerName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    AnimatedContent(
                        targetState = formatCallStatus(callState, elapsedSec),
                        label = "call_status_transition",
                    ) { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                    if (callState.isAudioOnlyFallback) {
                        Text(
                            text = callState.fallbackBanner ?: "Audio-only fallback active",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFD166),
                        )
                    }
                }

                if (callState.phase == CallPhase.INCOMING_RINGING) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CallRoundActionButton(
                            icon = Icons.Rounded.CallEnd,
                            label = "Decline",
                            containerColor = Color(0xFFE53935),
                            contentColor = Color.White,
                            size = 68.dp,
                            onClick = onReject,
                        )
                        CallRoundActionButton(
                            icon = Icons.Rounded.Call,
                            label = "Answer",
                            containerColor = Color(0xFF2E9D63),
                            contentColor = Color.White,
                            size = 68.dp,
                            onClick = onAccept,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.padding(bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.White.copy(alpha = 0.1f))
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            CallRoundActionButton(
                                icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                label = if (callState.isMuted) "Unmute" else "Mute",
                                containerColor = if (callState.isMuted) Color.White else Color.White.copy(alpha = 0.16f),
                                contentColor = if (callState.isMuted) Color(0xFF1D1520) else Color.White,
                                onClick = onToggleMute,
                            )
                            CallRoundActionButton(
                                icon = if (callState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Hearing,
                                label = if (callState.isSpeakerOn) "Speaker" else "Earpiece",
                                containerColor = if (callState.isSpeakerOn) Color.White else Color.White.copy(alpha = 0.16f),
                                contentColor = if (callState.isSpeakerOn) Color(0xFF1D1520) else Color.White,
                                onClick = onToggleSpeaker,
                            )
                            CallRoundActionButton(
                                icon = if (callState.isVideoEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                                label = if (callState.isVideoEnabled) "Cam On" else "Cam Off",
                                containerColor = if (callState.isVideoEnabled) Color.White else Color.White.copy(alpha = 0.16f),
                                contentColor = if (callState.isVideoEnabled) Color(0xFF1D1520) else Color.White,
                                onClick = onToggleCamera,
                            )
                            if (callState.isVideoEnabled) {
                                CallRoundActionButton(
                                    icon = Icons.Rounded.Cameraswitch,
                                    label = "Flip",
                                    containerColor = Color.White.copy(alpha = 0.16f),
                                    contentColor = Color.White,
                                    onClick = onSwitchCamera,
                                )
                            }
                        }
                        CallRoundActionButton(
                            icon = Icons.Rounded.CallEnd,
                            label = "End Call",
                            containerColor = Color(0xFFE53935),
                            contentColor = Color.White,
                            size = 64.dp,
                            onClick = onEnd,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallRoundActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    size: Dp = 54.dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            modifier = Modifier.size(size),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(size * 0.48f),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
        )
    }
}

private fun formatCallStatus(callState: ActiveCallState, elapsedSec: Long): String = when {
    callState.audioFocusPaused -> "Paused for phone call"
    callState.phase == CallPhase.OUTGOING_RINGING -> "Calling..."
    callState.phase == CallPhase.INCOMING_RINGING -> "Incoming call..."
    callState.phase == CallPhase.CONNECTING -> "Connecting..."
    callState.phase == CallPhase.RECONNECTING -> "Reconnecting..."
    callState.phase == CallPhase.ACTIVE -> "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60)
    else -> ""
}
