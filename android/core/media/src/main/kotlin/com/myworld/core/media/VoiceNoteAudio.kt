package com.myworld.core.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class RecordedVoiceNote(
    val file: File,
    val mimeType: String,
    val durationMs: Long,
    val sizeBytes: Long,
)

class VoiceNoteRecorder(
    private val context: Context,
) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L

    fun startRecording(): File {
        stopAndReleaseQuietly()
        val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
        val target = File(dir, "voice_${UUID.randomUUID()}.m4a")
        val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        rec.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64_000)
            setAudioSamplingRate(32_000)
            setMaxDuration(300_000) // 5-minute max voice note
            setOutputFile(target.absolutePath)
            prepare()
            start()
        }
        recorder = rec
        outputFile = target
        startedAtMs = System.currentTimeMillis()
        return target
    }

    fun stopRecording(): RecordedVoiceNote? {
        val file = outputFile ?: return null
        val duration = maxOf(500L, System.currentTimeMillis() - startedAtMs)
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile = null
        if (!file.exists() || file.length() <= 0L) return null
        return RecordedVoiceNote(
            file = file,
            mimeType = "audio/mp4",
            durationMs = duration,
            sizeBytes = file.length(),
        )
    }

    fun cancelRecording() {
        val file = outputFile
        stopAndReleaseQuietly()
        file?.delete()
    }

    private fun stopAndReleaseQuietly() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile = null
    }
}

@Singleton
class VoiceNotePlayer @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var player: MediaPlayer? = null
    private var currentKey: String? = null

    fun playOrToggle(
        key: String,
        sourceUrlOrPath: String,
        onStateChanged: (playingKey: String?) -> Unit,
    ) {
        val active = player
        if (currentKey == key && active != null) {
            if (active.isPlaying) {
                active.pause()
                onStateChanged(null)
            } else {
                active.start()
                onStateChanged(key)
            }
            return
        }

        stop()
        runCatching {
            val mp = MediaPlayer().apply {
                if (sourceUrlOrPath.startsWith("http") || sourceUrlOrPath.startsWith("content://")) {
                    setDataSource(context, android.net.Uri.parse(sourceUrlOrPath))
                } else {
                    setDataSource(sourceUrlOrPath)
                }
                setOnPreparedListener {
                    it.start()
                    onStateChanged(key)
                }
                setOnCompletionListener {
                    currentKey = null
                    onStateChanged(null)
                }
                setOnErrorListener { _, _, _ ->
                    currentKey = null
                    onStateChanged(null)
                    true
                }
                prepareAsync()
            }
            player = mp
            currentKey = key
        }.onFailure {
            currentKey = null
            onStateChanged(null)
        }
    }

    fun stop() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        currentKey = null
    }
}
