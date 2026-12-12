package com.myworld.core.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plays gentle in-app sound chimes and posts local notifications when WebSocket events arrive
 * (even without an external Firebase project configured).
 */
@Singleton
class InAppSoundEffectPlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lastChimeMs: Long = 0L

    fun playMessageChime() {
        playToneOrNotificationSound(ToneGenerator.TONE_PROP_BEEP, 120)
        vibrateShort()
    }

    fun playAlertChime() {
        playToneOrNotificationSound(ToneGenerator.TONE_PROP_ACK, 150)
        vibrateShort()
    }

    fun postLocalAlert(
        notificationId: Int,
        channelId: String,
        title: String,
        body: String,
        openTab: String,
    ) {
        if (!hasPostPermission()) return
        MyWorldNotificationChannels.ensureCreated(context)

        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, openTab)
        }
        val pendingIntent = launchIntent?.let {
            PendingIntent.getActivity(
                context,
                notificationId,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_myworld)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .apply {
                if (pendingIntent != null) setContentIntent(pendingIntent)
            }
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notif)
        }
    }

    private fun playToneOrNotificationSound(toneType: Int, durationMs: Int) {
        val now = System.currentTimeMillis()
        if (now - lastChimeMs < 700L) return
        lastChimeMs = now

        val am = context.getSystemService(AudioManager::class.java)
        if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return

        scope.launch {
            val playedRingtone = runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return@runCatching false
                val ringtone = RingtoneManager.getRingtone(context, uri) ?: return@runCatching false
                ringtone.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                ringtone.play()
                true
            }.getOrDefault(false)

            if (!playedRingtone) {
                runCatching {
                    val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
                    tg.startTone(toneType, durationMs)
                }
            }
        }
    }

    private fun vibrateShort() {
        val am = context.getSystemService(AudioManager::class.java)
        if (am != null && am.ringerMode == AudioManager.RINGER_MODE_SILENT) return
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun hasPostPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    companion object {
        const val EXTRA_OPEN_TAB = "open_tab"
    }
}
