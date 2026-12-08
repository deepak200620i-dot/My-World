package com.myworld.feature.calling

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.myworld.core.designsystem.components.PartnerAvatar
import com.myworld.core.model.ActiveCallState
import com.myworld.core.model.CallPhase
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.webrtc.EglBase
import org.webrtc.SurfaceViewRenderer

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

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF141118),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (callState.isVideoEnabled && callState.phase == CallPhase.ACTIVE) {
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
                    Spacer(modifier = Modifier.height(24.dp))
                    if (!callState.isVideoEnabled || callState.phase != CallPhase.ACTIVE) {
                        PartnerAvatar(
                            displayName = callState.partnerName,
                            imageUrl = null,
                            backgroundColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            size = 88.dp,
                        )
                    }
                    Text(
                        text = callState.partnerName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    val statusLabel = when {
                        callState.audioFocusPaused -> "Paused for phone call"
                        callState.phase == CallPhase.OUTGOING_RINGING -> "Calling..."
                        callState.phase == CallPhase.INCOMING_RINGING -> "Incoming call..."
                        callState.phase == CallPhase.CONNECTING -> "Connecting..."
                        callState.phase == CallPhase.RECONNECTING -> "Reconnecting..."
                        callState.phase == CallPhase.ACTIVE -> "%02d:%02d".format(elapsedSec / 60, elapsedSec % 60)
                        else -> ""
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    if (callState.isAudioOnlyFallback) {
                        Text(
                            text = "Audio-only fallback active",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFD166),
                        )
                    }
                }

                if (callState.phase == CallPhase.INCOMING_RINGING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Button(
                            onClick = onReject,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        ) { Text("Decline") }
                        Button(
                            onClick = onAccept,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E9D63)),
                        ) { Text("Answer") }
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.1f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            OutlinedButton(onClick = onToggleMute) {
                                Text(if (callState.isMuted) "Unmute" else "Mute", color = Color.White)
                            }
                            OutlinedButton(onClick = onToggleSpeaker) {
                                Text(if (callState.isSpeakerOn) "Speaker" else "Earpiece", color = Color.White)
                            }
                            OutlinedButton(onClick = onToggleCamera) {
                                Text(if (callState.isVideoEnabled) "Cam Off" else "Cam On", color = Color.White)
                            }
                            if (callState.isVideoEnabled) {
                                OutlinedButton(onClick = onSwitchCamera) {
                                    Text("Flip", color = Color.White)
                                }
                            }
                        }
                        Button(
                            onClick = onEnd,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("End Call")
                        }
                    }
                }
            }
        }
    }
}
