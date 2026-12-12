package com.myworld.core.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager

object MyWorldNotificationChannels {
    // v2 channel IDs ensure sound, ringtone AudioAttributes, and vibration take effect cleanly
    // even on devices that previously cached older silent channels.
    const val MESSAGES = "myworld_messages_v2"
    const val CALLS = "myworld_calls_v2"
    const val CALENDAR = "myworld_calendar_v2"
    const val GAMES = "myworld_games_v2"
    const val MOOD = "myworld_mood_v2"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        // Clean up legacy channels if present so users don't see duplicate categories in OS settings.
        listOf("myworld_messages", "myworld_calls", "myworld_calendar", "myworld_games", "myworld_mood").forEach { legacy ->
            runCatching { manager.deleteNotificationChannel(legacy) }
        }

        val notifSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notifAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val ringtoneSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: notifSound
        val ringtoneAudioAttr = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val channels = listOf(
            NotificationChannel(MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Chat messages, voice notes, photos, and stickers"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 180, 100, 180)
                setSound(notifSound, notifAudioAttr)
            },
            NotificationChannel(CALLS, "Voice & Video Calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Incoming voice and video calls"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 800)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(ringtoneSound, ringtoneAudioAttr)
            },
            NotificationChannel(CALENDAR, "Love Calendar & Dates", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Anniversaries, reminders, and Virtual Date invites"
                enableVibration(true)
                setSound(notifSound, notifAudioAttr)
            },
            NotificationChannel(GAMES, "Game Invitations & Turns", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Partner moves and game invites"
                enableVibration(true)
                setSound(notifSound, notifAudioAttr)
            },
            NotificationChannel(MOOD, "Partner Mood Updates", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Partner mood changes"
                enableVibration(true)
                setSound(notifSound, notifAudioAttr)
            },
        )
        manager.createNotificationChannels(channels)
    }
}
