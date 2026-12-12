package com.myworld.core.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.myworld.core.network.MyWorldApiClient
import com.myworld.core.network.OutboxWorkTrigger
import com.myworld.core.network.TokenStore
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Handles FCM registration token rotation and wake-up alerts.
 * Push receipt is treated strictly as a wake-up/reconciliation trigger, never proof of delivery.
 */
@AndroidEntryPoint
class MyWorldFirebaseMessagingService : FirebaseMessagingService() {

    @Inject lateinit var apiClient: MyWorldApiClient
    @Inject lateinit var tokenStore: TokenStore
    @Inject lateinit var outboxWorkTrigger: OutboxWorkTrigger

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        if (tokenStore.read() == null) return
        serviceScope.launch {
            runCatching { apiClient.registerFcmToken(token) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        MyWorldNotificationChannels.ensureCreated(applicationContext)
        val eventType = message.data["eventType"].orEmpty()
        val coupleId = message.data["coupleId"].orEmpty()
        if (eventType != "CALL_RING") {
            outboxWorkTrigger.scheduleMessageSync(coupleId)
        }

        val isForeground = ProcessLifecycleOwner.get().lifecycle.currentState
            .isAtLeast(Lifecycle.State.STARTED)
        if (isForeground) return

        val hasPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!hasPermission) return

        val isCallRing = eventType == "CALL_RING"
        val isCalendarWake = eventType == "CALENDAR_WAKE"
        val isGameTurn = eventType == "GAME_TURN"
        val channelId = when {
            isCallRing -> MyWorldNotificationChannels.CALLS
            isCalendarWake -> MyWorldNotificationChannels.CALENDAR
            isGameTurn -> MyWorldNotificationChannels.GAMES
            else -> MyWorldNotificationChannels.MESSAGES
        }
        val title = message.notification?.title
            ?: if (isCallRing) "Incoming call" else "My World"
        val body = message.notification?.body
            ?: if (isCallRing) "${message.data["callerName"] ?: "Partner"} is calling" else "New activity in My World"
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                "open_tab",
                when {
                    isCallRing -> "call"
                    isCalendarWake -> "together"
                    isGameTurn -> "games"
                    else -> "chat"
                },
            )
        }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                if (isCallRing) 1002 else 1001,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.drawable.ic_stat_myworld)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(!isCallRing)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setPriority(if (isCallRing) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .apply {
                if (isCallRing) {
                    setCategory(NotificationCompat.CATEGORY_CALL)
                    if (pendingIntent != null) setFullScreenIntent(pendingIntent, true)
                }
                if (pendingIntent != null) setContentIntent(pendingIntent)
            }
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(
                if (isCallRing) NOTIF_ID_CALL else NOTIF_ID_MESSAGE,
                notification,
            )
        }
    }

    private companion object {
        const val NOTIF_ID_MESSAGE = 2001
        const val NOTIF_ID_CALL = 3001
    }
}
