package com.myworld.feature.calling

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plays incoming call ringtone + gentle vibration and outgoing ringback tones,
 * respecting the device ringer mode and cleaning up deterministically.
 */
@Singleton
class CallRingtoneController @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var ringtone: Ringtone? = null
    private var ringbackJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    fun startIncomingRingtone() {
        stopAll()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        if (ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                val player = RingtoneManager.getRingtone(context, uri)?.apply {
                    audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        isLooping = true
                    }
                    play()
                }
                ringtone = player
            }
        }

        if (ringerMode != AudioManager.RINGER_MODE_SILENT) {
            startVibrationLoop()
        }
    }

    fun startOutgoingRingback() {
        stopAll()
        ringbackJob = scope.launch {
            val generator = runCatching {
                ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
            }.getOrNull() ?: return@launch
            toneGenerator = generator
            try {
                while (isActive) {
                    runCatching { generator.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1400) }
                    delay(3500L)
                }
            } finally {
                runCatching { generator.stopTone() }
                runCatching { generator.release() }
                if (toneGenerator === generator) {
                    toneGenerator = null
                }
            }
        }
    }

    fun stopAll() {
        runCatching { ringtone?.stop() }
        ringtone = null

        ringbackJob?.cancel()
        ringbackJob = null

        runCatching { toneGenerator?.stopTone() }
        runCatching { toneGenerator?.release() }
        toneGenerator = null

        stopVibration()
    }

    private fun startVibrationLoop() {
        val pattern = longArrayOf(0L, 650L, 1000L)
        runCatching {
            val vibrator = currentVibrator() ?: return@runCatching
            if (!vibrator.hasVibrator()) return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, 0)
            }
        }
    }

    private fun stopVibration() {
        runCatching { currentVibrator()?.cancel() }
    }

    private fun currentVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
