package com.myworld.notifications

import com.myworld.shared.BadRequestException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

data class NotificationPreferenceDto(
    val category: String,
    val enabled: Boolean,
    val previewMode: String,
    val quietHoursStart: String?,
    val quietHoursEnd: String?,
)

@Service
class NotificationService(
    private val deviceTokenRepository: DeviceTokenRepository,
    private val prefRepository: UserNotificationPreferenceRepository,
    private val pushGateway: PushGateway,
    private val clock: Clock,
) {

    @Transactional
    fun registerToken(userId: UUID, fcmToken: String) {
        val trimmed = fcmToken.trim()
        if (trimmed.isEmpty()) throw BadRequestException("INVALID_FCM_TOKEN", "FCM token cannot be blank")
        val now = clock.instant()
        val existing = deviceTokenRepository.findByFcmToken(trimmed)
        if (existing != null) {
            if (existing.userId != userId) {
                // Reassign device token cleanly if a new account signed in on the same device.
                deviceTokenRepository.delete(existing)
                deviceTokenRepository.flush()
                deviceTokenRepository.save(
                    DeviceTokenEntity(
                        id = UUID.randomUUID(),
                        userId = userId,
                        fcmToken = trimmed,
                        lastSeenAt = now,
                    ),
                )
            } else {
                existing.revokedAt = null
                existing.lastSeenAt = now
                deviceTokenRepository.save(existing)
            }
        } else {
            deviceTokenRepository.save(
                DeviceTokenEntity(
                    id = UUID.randomUUID(),
                    userId = userId,
                    fcmToken = trimmed,
                    lastSeenAt = now,
                ),
            )
        }
    }

    @Transactional
    fun revokeToken(userId: UUID, fcmToken: String) {
        val existing = deviceTokenRepository.findByFcmToken(fcmToken.trim()) ?: return
        if (existing.userId == userId && existing.revokedAt == null) {
            existing.revokedAt = clock.instant()
            deviceTokenRepository.save(existing)
        }
    }

    @Transactional(readOnly = true)
    fun getPreferences(userId: UUID): List<NotificationPreferenceDto> {
        val stored = prefRepository.findAllByIdUserId(userId).associateBy { it.id.category }
        return NotificationCategory.entries.map { cat ->
            val entity = stored[cat.name]
            NotificationPreferenceDto(
                category = cat.name,
                enabled = entity?.enabled ?: true,
                previewMode = entity?.previewMode ?: NotificationPreviewMode.GENERIC.name,
                quietHoursStart = entity?.quietHoursStart?.toString(),
                quietHoursEnd = entity?.quietHoursEnd?.toString(),
            )
        }
    }

    @Transactional
    fun updatePreference(
        userId: UUID,
        categoryRaw: String,
        enabled: Boolean,
        previewModeRaw: String,
        quietStart: String?,
        quietEnd: String?,
    ): NotificationPreferenceDto {
        val category = try {
            NotificationCategory.valueOf(categoryRaw.uppercase().trim())
        } catch (_: Exception) {
            throw BadRequestException("INVALID_CATEGORY", "Unknown notification category")
        }
        val previewMode = try {
            NotificationPreviewMode.valueOf(previewModeRaw.uppercase().trim())
        } catch (_: Exception) {
            throw BadRequestException("INVALID_PREVIEW_MODE", "Unknown preview mode")
        }
        val start = quietStart?.takeIf { it.isNotBlank() }?.let { LocalTime.parse(it) }
        val end = quietEnd?.takeIf { it.isNotBlank() }?.let { LocalTime.parse(it) }

        val entity = prefRepository.save(
            UserNotificationPreferenceEntity(
                id = NotificationPrefId(userId = userId, category = category.name),
                enabled = enabled,
                previewMode = previewMode.name,
                quietHoursStart = start,
                quietHoursEnd = end,
            ),
        )
        return NotificationPreferenceDto(
            category = entity.id.category,
            enabled = entity.enabled,
            previewMode = entity.previewMode,
            quietHoursStart = entity.quietHoursStart?.toString(),
            quietHoursEnd = entity.quietHoursEnd?.toString(),
        )
    }

    /**
     * Dispatches a generic wake-up push alert for a new message (never claiming delivery).
     */
    @Transactional
    fun notifyNewMessage(
        recipientUserId: UUID,
        coupleId: UUID,
        senderDisplayName: String,
        serverSequence: Long,
    ) {
        val pref = prefRepository.findById(NotificationPrefId(recipientUserId, NotificationCategory.MESSAGES.name))
            .orElse(null)
        if (pref != null && !pref.enabled) return
        if (pref != null && isWithinQuietHours(pref.quietHoursStart, pref.quietHoursEnd)) return

        val previewMode = pref?.previewMode ?: NotificationPreviewMode.GENERIC.name
        val body = when (previewMode) {
            NotificationPreviewMode.HIDDEN.name -> "New activity in My World"
            else -> "New message from $senderDisplayName"
        }

        val tokens = deviceTokenRepository.findAllByUserIdAndRevokedAtIsNull(recipientUserId)
        val now = clock.instant()
        for (token in tokens) {
            val valid = pushGateway.send(
                PushDispatchCommand(
                    recipientUserId = recipientUserId,
                    fcmToken = token.fcmToken,
                    category = NotificationCategory.MESSAGES,
                    title = "My World",
                    body = body,
                    dataPayload = mapOf(
                        "eventType" to "MESSAGE_WAKE",
                        "coupleId" to coupleId.toString(),
                        "serverSequence" to serverSequence.toString(),
                    ),
                    highPriority = false,
                ),
            )
            if (!valid) {
                token.revokedAt = now
                deviceTokenRepository.save(token)
            }
        }
    }

    /**
     * Dispatches a high-priority FCM wake-up for an urgent incoming call.
     */
    @Transactional
    fun notifyIncomingCall(
        recipientUserId: UUID,
        coupleId: UUID,
        callId: UUID,
        callerDisplayName: String,
        callType: String,
    ) {
        val pref = prefRepository.findById(NotificationPrefId(recipientUserId, NotificationCategory.CALLS.name))
            .orElse(null)
        if (pref != null && !pref.enabled) return

        val tokens = deviceTokenRepository.findAllByUserIdAndRevokedAtIsNull(recipientUserId)
        val now = clock.instant()
        for (token in tokens) {
            val valid = pushGateway.send(
                PushDispatchCommand(
                    recipientUserId = recipientUserId,
                    fcmToken = token.fcmToken,
                    category = NotificationCategory.CALLS,
                    title = "Incoming ${callType.lowercase()} call",
                    body = "$callerDisplayName is calling you",
                    dataPayload = mapOf(
                        "eventType" to "CALL_RING",
                        "coupleId" to coupleId.toString(),
                        "callId" to callId.toString(),
                        "callType" to callType,
                        "callerName" to callerDisplayName,
                    ),
                    highPriority = true,
                ),
            )
            if (!valid) {
                token.revokedAt = now
                deviceTokenRepository.save(token)
            }
        }
    }

    /**
     * Dispatches a push wake-up for a newly scheduled or updated calendar milestone or virtual date.
     */
    @Transactional
    fun notifyCalendarUpdate(
        recipientUserId: UUID,
        coupleId: UUID,
        actorDisplayName: String,
        kind: String,
        title: String,
        entityId: UUID,
    ) {
        val pref = prefRepository.findById(NotificationPrefId(recipientUserId, NotificationCategory.CALENDAR.name))
            .orElse(null)
        if (pref != null && !pref.enabled) return
        if (pref != null && isWithinQuietHours(pref.quietHoursStart, pref.quietHoursEnd)) return

        val previewMode = pref?.previewMode ?: NotificationPreviewMode.GENERIC.name
        val body = when (previewMode) {
            NotificationPreviewMode.HIDDEN.name -> "New shared plan in My World"
            NotificationPreviewMode.FULL.name -> "$actorDisplayName updated $kind: $title"
            else -> "$actorDisplayName updated your shared plans"
        }

        val tokens = deviceTokenRepository.findAllByUserIdAndRevokedAtIsNull(recipientUserId)
        val now = clock.instant()
        for (token in tokens) {
            val valid = pushGateway.send(
                PushDispatchCommand(
                    recipientUserId = recipientUserId,
                    fcmToken = token.fcmToken,
                    category = NotificationCategory.CALENDAR,
                    title = "My World",
                    body = body,
                    dataPayload = mapOf(
                        "eventType" to "CALENDAR_WAKE",
                        "coupleId" to coupleId.toString(),
                        "entityType" to kind,
                        "entityId" to entityId.toString(),
                    ),
                    highPriority = false,
                ),
            )
            if (!valid) {
                token.revokedAt = now
                deviceTokenRepository.save(token)
            }
        }
    }

    /**
     * Dispatches a push wake-up for a game invite or partner turn.
     */
    @Transactional
    fun notifyGameTurn(
        recipientUserId: UUID,
        coupleId: UUID,
        actorDisplayName: String,
        gameType: String,
        summary: String,
        sessionId: UUID,
    ) {
        val pref = prefRepository.findById(NotificationPrefId(recipientUserId, NotificationCategory.GAMES.name))
            .orElse(null)
        if (pref != null && !pref.enabled) return
        if (pref != null && isWithinQuietHours(pref.quietHoursStart, pref.quietHoursEnd)) return

        val previewMode = pref?.previewMode ?: NotificationPreviewMode.GENERIC.name
        val body = when (previewMode) {
            NotificationPreviewMode.HIDDEN.name -> "New game activity in My World"
            NotificationPreviewMode.FULL.name -> "$actorDisplayName ($gameType): $summary"
            else -> "$actorDisplayName made a move in My World Games"
        }

        val tokens = deviceTokenRepository.findAllByUserIdAndRevokedAtIsNull(recipientUserId)
        val now = clock.instant()
        for (token in tokens) {
            val valid = pushGateway.send(
                PushDispatchCommand(
                    recipientUserId = recipientUserId,
                    fcmToken = token.fcmToken,
                    category = NotificationCategory.GAMES,
                    title = "My World Games",
                    body = body,
                    dataPayload = mapOf(
                        "eventType" to "GAME_TURN",
                        "coupleId" to coupleId.toString(),
                        "sessionId" to sessionId.toString(),
                        "gameType" to gameType,
                    ),
                    highPriority = false,
                ),
            )
            if (!valid) {
                token.revokedAt = now
                deviceTokenRepository.save(token)
            }
        }
    }

    private fun isWithinQuietHours(start: LocalTime?, end: LocalTime?): Boolean {
        if (start == null || end == null) return false
        val nowTime = LocalTime.ofInstant(clock.instant(), ZoneOffset.UTC)
        return if (start <= end) {
            nowTime >= start && nowTime <= end
        } else {
            nowTime >= start || nowTime <= end
        }
    }
}
