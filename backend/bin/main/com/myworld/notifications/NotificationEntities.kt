package com.myworld.notifications

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.springframework.data.jpa.repository.JpaRepository
import java.io.Serializable
import java.time.Instant
import java.time.LocalTime
import java.util.UUID

enum class NotificationCategory {
    MESSAGES,
    CALLS,
    CALENDAR,
    GAMES,
    MOOD,
}

enum class NotificationPreviewMode {
    GENERIC,
    FULL,
    HIDDEN,
}

@Entity
@Table(name = "device_tokens")
class DeviceTokenEntity(
    @Id
    val id: UUID,
    @Column(name = "user_id", nullable = false)
    val userId: UUID,
    @Column(name = "fcm_token", nullable = false, unique = true, length = 512)
    var fcmToken: String,
    @Column(name = "platform", nullable = false, length = 16)
    val platform: String = "ANDROID",
    @Column(name = "last_seen_at", nullable = false)
    var lastSeenAt: Instant = Instant.now(),
    @Column(name = "revoked_at")
    var revokedAt: Instant? = null,
)

@Embeddable
data class NotificationPrefId(
    @Column(name = "user_id")
    val userId: UUID = UUID(0, 0),
    @Column(name = "category", length = 32)
    val category: String = NotificationCategory.MESSAGES.name,
) : Serializable

@Entity
@Table(name = "user_notification_preferences")
class UserNotificationPreferenceEntity(
    @EmbeddedId
    val id: NotificationPrefId,
    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = true,
    @Column(name = "preview_mode", nullable = false, length = 24)
    var previewMode: String = NotificationPreviewMode.GENERIC.name,
    @Column(name = "quiet_hours_start")
    var quietHoursStart: LocalTime? = null,
    @Column(name = "quiet_hours_end")
    var quietHoursEnd: LocalTime? = null,
)

interface DeviceTokenRepository : JpaRepository<DeviceTokenEntity, UUID> {
    fun findByFcmToken(fcmToken: String): DeviceTokenEntity?
    fun findAllByUserIdAndRevokedAtIsNull(userId: UUID): List<DeviceTokenEntity>
}

interface UserNotificationPreferenceRepository : JpaRepository<UserNotificationPreferenceEntity, NotificationPrefId> {
    fun findAllByIdUserId(userId: UUID): List<UserNotificationPreferenceEntity>
}
