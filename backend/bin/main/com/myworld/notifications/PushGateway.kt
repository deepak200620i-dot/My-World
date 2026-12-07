package com.myworld.notifications

import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.util.UUID

data class PushDispatchCommand(
    val recipientUserId: UUID,
    val fcmToken: String,
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val dataPayload: Map<String, String>,
    val highPriority: Boolean,
)

interface PushGateway {
    /**
     * Best-effort push dispatch. Returns false if the token is permanently invalid/unregistered.
     */
    fun send(command: PushDispatchCommand): Boolean
}

/**
 * Default no-op/log-safe gateway when FCM credentials are not configured in local dev.
 * Never logs message content, tokens, or private URLs.
 */
@Component
class LoggingPushGateway : PushGateway {
    private val log = LoggerFactory.getLogger(LoggingPushGateway::class.java)

    override fun send(command: PushDispatchCommand): Boolean {
        log.debug(
            "Push wake-up queued category={} highPriority={} recipient={}",
            command.category,
            command.highPriority,
            command.recipientUserId,
        )
        return true
    }
}
