package com.myworld.core.network

import com.myworld.core.common.BackoffCalculator
import com.myworld.core.common.DispatcherProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

enum class WsConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

sealed interface CoupleRealtimeEvent {
    data class MessageCreated(val message: ChatMessageDto) : CoupleRealtimeEvent
    data class MessageReceipt(
        val messageIds: List<String>,
        val recipientId: String,
        val deliveredAt: String?,
        val readAt: String?,
    ) : CoupleRealtimeEvent
    data class MessageDeleted(
        val messageId: String,
        val serverSequence: Long,
        val deletedAt: String,
    ) : CoupleRealtimeEvent
    data class TypingState(
        val userId: String,
        val isTyping: Boolean,
        val expiresAt: String,
    ) : CoupleRealtimeEvent
    data class CallSignal(
        val callId: String,
        val fromUserId: String,
        val signalType: String,
        val callType: String,
        val payload: String? = null,
    ) : CoupleRealtimeEvent
    data object CoupleSettingsUpdated : CoupleRealtimeEvent
    data object MoodUpdated : CoupleRealtimeEvent
    data object CalendarChanged : CoupleRealtimeEvent
    data object VirtualDateChanged : CoupleRealtimeEvent
    data class GameStateUpdated(val session: GameSessionDto) : CoupleRealtimeEvent
}

@Serializable
private data class RawEnvelopeDto(
    val type: String,
    val payload: JsonElement,
)

@Serializable
private data class ReceiptPayloadDto(
    val messageIds: List<String> = emptyList(),
    val recipientId: String,
    val deliveredAt: String? = null,
    val readAt: String? = null,
)

@Serializable
private data class DeletedPayloadDto(
    val messageId: String,
    val serverSequence: Long,
    val deletedAt: String,
)

@Serializable
private data class TypingPayloadDto(
    val userId: String,
    val isTyping: Boolean,
    val expiresAt: String,
)

@Serializable
private data class CallSignalPayloadDto(
    val callId: String,
    val fromUserId: String,
    val signalType: String,
    val callType: String,
    val payload: String? = null,
)

@Serializable
private data class OutgoingCallSignalDto(
    val callId: String,
    val signalType: String,
    val payload: String? = null,
)

/**
 * Foreground-only STOMP-over-OkHttp WebSocket client.
 * Never stays open in the background; reconnects with exponential backoff + jitter.
 */
@Singleton
class ChatWebSocketClient @Inject constructor(
    @Named("authed") private val okHttpClient: OkHttpClient,
    private val tokenStore: TokenStore,
    private val endpointConfig: BackendEndpointConfig,
    private val json: Json,
    dispatchers: DispatcherProvider,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _connectionState = MutableStateFlow(WsConnectionState.DISCONNECTED)
    val connectionState: StateFlow<WsConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<CoupleRealtimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<CoupleRealtimeEvent> = _events.asSharedFlow()

    private var activeCoupleId: String? = null
    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt = 0
    private var foregroundEnabled = false

    @Synchronized
    fun startForeground(coupleId: String) {
        if (foregroundEnabled && activeCoupleId == coupleId && webSocket != null) return
        foregroundEnabled = true
        activeCoupleId = coupleId
        reconnectAttempt = 0
        connectInternal()
    }

    @Synchronized
    fun stop() {
        foregroundEnabled = false
        reconnectJob?.cancel()
        reconnectJob = null
        webSocket?.close(1000, "Backgrounded")
        webSocket = null
        _connectionState.value = WsConnectionState.DISCONNECTED
    }

    fun sendTyping(coupleId: String, isTyping: Boolean) {
        val ws = webSocket ?: return
        if (_connectionState.value != WsConnectionState.CONNECTED) return
        val body = """{"isTyping":$isTyping}"""
        val frame = buildStompFrame(
            command = "SEND",
            headers = mapOf(
                "destination" to "/app/couples.$coupleId.typing",
                "content-type" to "application/json",
            ),
            body = body,
        )
        ws.send(frame)
    }

    fun sendCallSignal(coupleId: String, callId: String, signalType: String, payload: String?): Boolean {
        val ws = webSocket ?: return false
        if (_connectionState.value != WsConnectionState.CONNECTED) return false
        val body = json.encodeToString(
            OutgoingCallSignalDto.serializer(),
            OutgoingCallSignalDto(callId = callId, signalType = signalType, payload = payload),
        )
        val frame = buildStompFrame(
            command = "SEND",
            headers = mapOf(
                "destination" to "/app/couples.$coupleId.call.signal",
                "content-type" to "application/json",
            ),
            body = body,
        )
        return ws.send(frame)
    }

    private fun connectInternal() {
        val coupleId = activeCoupleId ?: return
        val token = tokenStore.read()?.accessToken ?: return
        if (!foregroundEnabled) return

        webSocket?.cancel()
        _connectionState.value = WsConnectionState.CONNECTING

        val wsUrl = endpointConfig.apiBaseUrl.trimEnd('/')
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/ws"

        val request = Request.Builder()
            .url(wsUrl)
            .header("Authorization", "Bearer $token")
            .build()

        webSocket = okHttpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    val connectFrame = buildStompFrame(
                        command = "CONNECT",
                        headers = mapOf(
                            "accept-version" to "1.2",
                            "heart-beat" to "15000,15000",
                            "Authorization" to "Bearer $token",
                        ),
                    )
                    webSocket.send(connectFrame)
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleIncomingStompFrame(webSocket, coupleId, text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    scheduleReconnect()
                }
            },
        )
    }

    private fun handleIncomingStompFrame(ws: WebSocket, coupleId: String, raw: String) {
        val trimmed = raw.trim('\u0000', '\r', '\n')
        if (trimmed.isEmpty()) return
        val sections = trimmed.split("\n\n", limit = 2)
        val commandLine = sections.firstOrNull()?.lineSequence()?.firstOrNull()?.trim() ?: return

        when (commandLine) {
            "CONNECTED" -> {
                reconnectAttempt = 0
                _connectionState.value = WsConnectionState.CONNECTED
                ws.send(
                    buildStompFrame(
                        command = "SUBSCRIBE",
                        headers = mapOf(
                            "id" to "sub-couple-$coupleId",
                            "destination" to "/topic/couples.$coupleId",
                        ),
                    ),
                )
            }

            "MESSAGE" -> {
                val body = sections.getOrNull(1)?.trimEnd('\u0000') ?: return
                parseAndEmitEnvelope(body)
            }
        }
    }

    private fun parseAndEmitEnvelope(jsonBody: String) {
        val env = runCatching { json.decodeFromString<RawEnvelopeDto>(jsonBody) }.getOrNull() ?: return
        val event: CoupleRealtimeEvent? = when (env.type) {
            "MESSAGE_CREATED" -> runCatching {
                CoupleRealtimeEvent.MessageCreated(json.decodeFromJsonElement<ChatMessageDto>(env.payload))
            }.getOrNull()
            "MESSAGE_RECEIPT" -> runCatching {
                val p = json.decodeFromJsonElement<ReceiptPayloadDto>(env.payload)
                CoupleRealtimeEvent.MessageReceipt(p.messageIds, p.recipientId, p.deliveredAt, p.readAt)
            }.getOrNull()
            "MESSAGE_DELETED_FOR_EVERYONE" -> runCatching {
                val p = json.decodeFromJsonElement<DeletedPayloadDto>(env.payload)
                CoupleRealtimeEvent.MessageDeleted(p.messageId, p.serverSequence, p.deletedAt)
            }.getOrNull()
            "TYPING_STATE" -> runCatching {
                val p = json.decodeFromJsonElement<TypingPayloadDto>(env.payload)
                CoupleRealtimeEvent.TypingState(p.userId, p.isTyping, p.expiresAt)
            }.getOrNull()
            "CALL_SIGNAL" -> runCatching {
                val p = json.decodeFromJsonElement<CallSignalPayloadDto>(env.payload)
                CoupleRealtimeEvent.CallSignal(p.callId, p.fromUserId, p.signalType, p.callType, p.payload)
            }.getOrNull()
            "COUPLE_SETTINGS_UPDATED" -> CoupleRealtimeEvent.CoupleSettingsUpdated
            "MOOD_UPDATED", "MOOD_CLEARED" -> CoupleRealtimeEvent.MoodUpdated
            "CALENDAR_CHANGED" -> CoupleRealtimeEvent.CalendarChanged
            "VIRTUAL_DATE_CHANGED" -> CoupleRealtimeEvent.VirtualDateChanged
            "GAME_STATE_UPDATED" -> runCatching {
                CoupleRealtimeEvent.GameStateUpdated(json.decodeFromJsonElement<GameSessionDto>(env.payload))
            }.getOrNull()
            else -> null
        }
        if (event != null) {
            _events.tryEmit(event)
        }
    }

    @Synchronized
    private fun scheduleReconnect() {
        _connectionState.value = WsConnectionState.DISCONNECTED
        webSocket = null
        if (!foregroundEnabled) return
        reconnectJob?.cancel()
        val delayMs = BackoffCalculator.nextDelayMs(attempt = reconnectAttempt++)
        reconnectJob = scope.launch {
            delay(delayMs)
            if (isActive && foregroundEnabled) {
                connectInternal()
            }
        }
    }

    private fun buildStompFrame(
        command: String,
        headers: Map<String, String>,
        body: String = "",
    ): String = buildString {
        append(command).append('\n')
        headers.forEach { (k, v) ->
            append(k).append(':').append(v).append('\n')
        }
        append('\n')
        append(body)
        append('\u0000')
    }
}
