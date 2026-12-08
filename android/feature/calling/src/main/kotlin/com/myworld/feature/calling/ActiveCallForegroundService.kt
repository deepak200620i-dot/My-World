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
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

object CallNotificationHelper {
    const val CALL_NOTIFICATION_ID = 3001
    const val ACTION_ANSWER = "com.myworld.app.call.ANSWER"
    const val ACTION_DECLINE = "com.myworld.app.call.DECLINE"
    const val ACTION_HANGUP = "com.myworld.app.call.HANGUP"

    fun buildOngoingNotification(context: Context, partnerName: String): Notification {
        MyWorldNotificationChannels.ensureCreated(context)
        val person = Person.Builder().setName(partnerName).build()
        val hangUpIntent = PendingIntent.getBroadcast(
            context,
            301,
            Intent(context, CallActionReceiver::class.java).setAction(ACTION_HANGUP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context,
                300,
                it.apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        return NotificationCompat.Builder(context, MyWorldNotificationChannels.CALLS)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hangUpIntent))
            .setOngoing(true)
            .apply { if (launchIntent != null) setContentIntent(launchIntent) }
            .build()
    }

    fun showIncomingNotification(context: Context, partnerName: String, isVideo: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        MyWorldNotificationChannels.ensureCreated(context)
        val person = Person.Builder().setName(partnerName).build()
        val declineIntent = PendingIntent.getBroadcast(
            context,
            302,
            Intent(context, CallActionReceiver::class.java).setAction(ACTION_DECLINE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val answerIntent = PendingIntent.getBroadcast(
            context,
            303,
            Intent(context, CallActionReceiver::class.java).setAction(ACTION_ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context,
                304,
                it.apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notif = NotificationCompat.Builder(context, MyWorldNotificationChannels.CALLS)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentText(if (isVideo) "Incoming video call" else "Incoming voice call")
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person, declineIntent, answerIntent))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(true)
            .apply { if (launchIntent != null) setContentIntent(launchIntent) }
            .build()
        NotificationManagerCompat.from(context).notify(CALL_NOTIFICATION_ID, notif)
    }

    fun dismiss(context: Context) {
        NotificationManagerCompat.from(context).cancel(CALL_NOTIFICATION_ID)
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
        ServiceCompat.startForeground(this, CallNotificationHelper.CALL_NOTIFICATION_ID, notif, types)
        return START_NOT_STICKY
    }

    companion object {
        private const val EXTRA_PARTNER_NAME = "partner_name"
        private const val EXTRA_WITH_CAMERA = "with_camera"

        fun start(context: Context, partnerName: String, withCamera: Boolean) {
            val intent = Intent(context, ActiveCallForegroundService::class.java).apply {
                putExtra(EXTRA_PARTNER_NAME, partnerName)
                putExtra(EXTRA_WITH_CAMERA, withCamera)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ActiveCallForegroundService::class.java))
            CallNotificationHelper.dismiss(context)
        }
    }
}
