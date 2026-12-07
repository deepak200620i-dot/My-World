package com.myworld.notifications

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Optional
import java.util.UUID

class NotificationServiceTest {

    private val now = Instant.parse("2026-12-06T23:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    @Test
    fun `notifyNewMessage revokes invalid FCM token and respects quiet hours`() {
        val tokenRepo = mock<DeviceTokenRepository>()
        val prefRepo = mock<UserNotificationPreferenceRepository>()
        val gateway = mock<PushGateway>()

        val userId = UUID.randomUUID()
        val coupleId = UUID.randomUUID()
        val token = DeviceTokenEntity(id = UUID.randomUUID(), userId = userId, fcmToken = "fcm-tok-1")

        whenever(prefRepo.findById(NotificationPrefId(userId, NotificationCategory.MESSAGES.name)))
            .thenReturn(Optional.empty())
        whenever(tokenRepo.findAllByUserIdAndRevokedAtIsNull(userId)).thenReturn(listOf(token))
        whenever(gateway.send(any())).thenReturn(false)

        val service = NotificationService(tokenRepo, prefRepo, gateway, clock)
        service.notifyNewMessage(userId, coupleId, "Alice", 55L)

        val captor = argumentCaptor<PushDispatchCommand>()
        verify(gateway).send(captor.capture())
        assertEquals("New message from Alice", captor.firstValue.body)
        assertNotNull(token.revokedAt)

        // Quiet hours spanning 22:00 - 06:00 suppresses push at 23:00 UTC
        val quietPref = UserNotificationPreferenceEntity(
            id = NotificationPrefId(userId, NotificationCategory.MESSAGES.name),
            enabled = true,
            previewMode = NotificationPreviewMode.GENERIC.name,
            quietHoursStart = LocalTime.of(22, 0),
            quietHoursEnd = LocalTime.of(6, 0),
        )
        whenever(prefRepo.findById(NotificationPrefId(userId, NotificationCategory.MESSAGES.name)))
            .thenReturn(Optional.of(quietPref))
        val gateway2 = mock<PushGateway>()
        val service2 = NotificationService(tokenRepo, prefRepo, gateway2, clock)
        service2.notifyNewMessage(userId, coupleId, "Alice", 56L)
        verify(gateway2, never()).send(any())
    }
}
