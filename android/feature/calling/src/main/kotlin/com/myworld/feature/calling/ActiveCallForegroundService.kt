package com.myworld.feature.calling

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.myworld.core.notifications.MyWorldNotificationChannels
import com.myworld.core.notifications.R as NotificationR
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

object CallNotificationHelper {
    const val CALL_NOTIFICATION_ID = 3001
    const val ACTION_ANSWER = "com.myworld.app.call.ANSWER"
    const val ACTION_DECLINE = "com.myworld.app.call.DECLINE"
    const val ACTION_HANGUP = "com.myworld.app.call.HANGUP"
    const val EXTRA_CALL_ACTION = "call_action"
    const val EXTRA_CALL_ACTION_ANSWER = "ANSWER"

    fun safePartnerName(partnerName: String): String = partnerName.trim().ifEmpty { "Partner" }

    fun buildOngoingNotification(context: Context, partnerName: String): Notification {
        MyWorldNotificationChannels.ensureCreated(context)
        val safeName = safePartnerName(partnerName)
        val person = Person.Builder().setName(safeName).build()
        val hangUpIntent = PendingIntent.getBroadcast(
            context,
            301,
            Intent(context, CallActionReceiver::class.java).setAction(ACTION_HANGUP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val launchIntent = buildLaunchActivityPendingIntent(context, requestCode = 300, callAction = null)
        return runCatching {
            NotificationCompat.Builder(context, MyWorldNotificationChannels.CALLS)
                .setSmallIcon(NotificationR.drawable.ic_stat_myworld)
                .setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hangUpIntent))
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .apply { if (launchIntent != null) setContentIntent(launchIntent) }
                .build()
        }.getOrElse {
            NotificationCompat.Builder(context, MyWorldNotificationChannels.CALLS)
                .setSmallIcon(NotificationR.drawable.ic_stat_myworld)
                .setContentTitle(safeName)
                .setContentText("Ongoing call")
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .addAction(0, "End", hangUpIntent)
                .apply { if (launchIntent != null) setContentIntent(launchIntent) }
                .build()
        }
    }

    fun showIncomingNotification(context: Context, partnerName: String, isVideo: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        MyWorldNotificationChannels.ensureCreated(context)
        val safeName = safePartnerName(partnerName)
        val person = Person.Builder().setName(safeName).build()
        val declineIntent = PendingIntent.getBroadcast(
            context,
            302,
            Intent(context, CallActionReceiver::class.java).setAction(ACTION_DECLINE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val answerActivityIntent = buildLaunchActivityPendingIntent(
            context = context,
            requestCode = 303,
            callAction = EXTRA_CALL_ACTION_ANSWER,
        )
        val answerFallbackIntent = PendingIntent.getBroadcast(
            context,
            305,
            Intent(context, CallActionReceiver::class.java).setAction(ACTION_ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val answerIntent = answerActivityIntent ?: answerFallbackIntent
        val fullScreenIntent = buildLaunchActivityPendingIntent(context, requestCode = 304, callAction = null)
        val callLabel = if (isVideo) "Incoming video call" else "Incoming voice call"

        val notif = runCatching {
            NotificationCompat.Builder(context, MyWorldNotificationChannels.CALLS)
                .setSmallIcon(NotificationR.drawable.ic_stat_myworld)
                .setContentTitle(safeName)
                .setContentText(callLabel)
                .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, declineIntent, answerIntent))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .apply {
                    if (fullScreenIntent != null) {
                        setContentIntent(fullScreenIntent)
                        setFullScreenIntent(fullScreenIntent, true)
                    }
                }
                .build()
        }.getOrElse {
            NotificationCompat.Builder(context, MyWorldNotificationChannels.CALLS)
                .setSmallIcon(NotificationR.drawable.ic_stat_myworld)
                .setContentTitle(safeName)
                .setContentText(callLabel)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setOngoing(true)
                .setAutoCancel(false)
                .addAction(0, "Decline", declineIntent)
                .addAction(0, "Answer", answerIntent)
                .apply {
                    if (fullScreenIntent != null) {
                        setContentIntent(fullScreenIntent)
                        setFullScreenIntent(fullScreenIntent, true)
                    }
                }
                .build()
        }

        runCatching { NotificationManagerCompat.from(context).notify(CALL_NOTIFICATION_ID, notif) }
    }

    private fun buildLaunchActivityPendingIntent(
        context: Context,
        requestCode: Int,
        callAction: String?,
    ): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        intent.flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (callAction != null) {
            intent.putExtra(EXTRA_CALL_ACTION, callAction)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun dismiss(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(CALL_NOTIFICATION_ID) }
    }
}

@AndroidEntryPoint
class CallActionReceiver : BroadcastReceiver() {
    @Inject lateinit var callController: WebRtcCallController

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CallNotificationHelper.ACTION_ANSWER -> callController.acceptIncomingCall()
            CallNotificationHelper.ACTION_DECLINE -> callController.rejectIncomingCall()
            CallNotificationHelper.ACTION_HANGUP -> callController.endActiveCall()
        }
    }
}

class ActiveCallForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val partnerName = intent?.getStringExtra(EXTRA_PARTNER_NAME) ?: "Partner"
        val withCamera = intent?.getBooleanExtra(EXTRA_WITH_CAMERA, false) == true

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = CallNotificationHelper.buildOngoingNotification(this, partnerName)
        var types = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        } else {
            0
        }
        if (withCamera && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        ) {
            types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        runCatching {
            ServiceCompat.startForeground(this, CallNotificationHelper.CALL_NOTIFICATION_ID, notif, types)
        }.onFailure {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val EXTRA_PARTNER_NAME = "partner_name"
        private const val EXTRA_WITH_CAMERA = "with_camera"

        fun start(context: Context, partnerName: String, withCamera: Boolean) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                return
            }
            val intent = Intent(context, ActiveCallForegroundService::class.java).apply {
                putExtra(EXTRA_PARTNER_NAME, partnerName)
                putExtra(EXTRA_WITH_CAMERA, withCamera)
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, ActiveCallForegroundService::class.java)) }
            CallNotificationHelper.dismiss(context)
        }
    }
}
