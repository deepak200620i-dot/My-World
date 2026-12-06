package com.myworld.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object MyWorldNotificationChannels {
    const val MESSAGES = "myworld_messages"
    const val CALLS = "myworld_calls"
    const val CALENDAR = "myworld_calendar"
    const val GAMES = "myworld_games"
    const val MOOD = "myworld_mood"

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channels = listOf(
            NotificationChannel(MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CALLS, "Voice & Video Calls", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel(CALENDAR, "Love Calendar & Dates", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(GAMES, "Game Invitations & Turns", NotificationManager.IMPORTANCE_DEFAULT),
            NotificationChannel(MOOD, "Partner Mood Updates", NotificationManager.IMPORTANCE_LOW),
        )
        manager.createNotificationChannels(channels)
    }
}
