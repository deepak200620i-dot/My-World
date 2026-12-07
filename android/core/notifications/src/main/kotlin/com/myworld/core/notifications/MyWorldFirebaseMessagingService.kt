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
        val coupleId = message.data["coupleId"].orEmpty()
        outboxWorkTrigger.scheduleMessageSync(coupleId)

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

        val title = message.notification?.title ?: "My World"
        val body = message.notification?.body ?: "New activity in My World"
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_tab", "chat")
        }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                applicationContext,
                1001,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notification = NotificationCompat.Builder(applicationContext, MyWorldNotificationChannels.MESSAGES)
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply { if (pendingIntent != null) setContentIntent(pendingIntent) }
            .build()

        NotificationManagerCompat.from(applicationContext).notify(NOTIF_ID_MESSAGE, notification)
    }

    private companion object {
        const val NOTIF_ID_MESSAGE = 2001
    }
}
