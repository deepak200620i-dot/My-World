package com.myworld.core.notifications

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.myworld.core.network.MyWorldApiClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class NotificationDiagnosticsSnapshot(
    val notificationsEnabled: Boolean,
    val postPermissionGranted: Boolean,
    val messagesChannelEnabled: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val fcmConfigured: Boolean,
)

@Singleton
class NotificationDiagnostics @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiClient: MyWorldApiClient,
    private val soundEffectPlayer: InAppSoundEffectPlayer,
) {
    fun inspect(): NotificationDiagnosticsSnapshot {
        MyWorldNotificationChannels.ensureCreated(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = manager?.getNotificationChannel(MyWorldNotificationChannels.MESSAGES)
        val postPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val powerManager = context.getSystemService(PowerManager::class.java)
        val batteryIgnored = powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: false

        return NotificationDiagnosticsSnapshot(
            notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled(),
            postPermissionGranted = postPermission,
            messagesChannelEnabled = channel != null && channel.importance != NotificationManager.IMPORTANCE_NONE,
            batteryOptimizationIgnored = batteryIgnored,
            fcmConfigured = FirebaseApp.getApps(context).isNotEmpty(),
        )
    }

    suspend fun syncFcmTokenIfConfigured() {
        if (FirebaseApp.getApps(context).isEmpty()) return
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            if (!token.isNullOrBlank()) {
                apiClient.registerFcmToken(token)
            }
        }
    }

    fun sendTestNotification(): Boolean {
        val snapshot = inspect()
        soundEffectPlayer.playAlertChime()
        if (!snapshot.notificationsEnabled || !snapshot.postPermissionGranted) {
            return false
        }
        soundEffectPlayer.postLocalAlert(
            notificationId = 9001,
            channelId = MyWorldNotificationChannels.MESSAGES,
            title = "My World",
            body = "Sound and notifications are active for you two!",
            openTab = "home",
        )
        return true
    }
}
