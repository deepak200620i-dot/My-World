package com.myworld.core.media

import android.content.Context
import android.net.Uri
import com.myworld.core.common.DispatcherProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

data class UploadedPartInfo(
    val partNumber: Int,
    val eTag: String,
)

/**
 * Streams files up to 200 MB directly in bounded 8 KB I/O buffers (single PUT or 10 MB S3 multipart parts)
 * without loading entire files into JVM heap memory.
 */
@Singleton
class StreamingMediaUploader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dispatchers: DispatcherProvider,
) {
    // Dedicated raw client without API auth headers (S3 presigned URLs authenticate via signature query params).
    private val s3Client = OkHttpClient.Builder().build()

    suspend fun uploadSinglePut(
        presignedUrl: String,
        sourceUri: Uri,
        mimeType: String,
        totalBytes: Long,
        onProgress: suspend (Int) -> Unit,
    ): Unit = withContext(dispatchers.io) {
        val body = streamingRangeBody(
            sourceUri = sourceUri,
            offset = 0L,
            length = totalBytes,
            contentType = mimeType.toMediaType(),
            onBytesWritten = { written ->
                val pct = ((written * 100L) / maxOf(1L, totalBytes)).toInt().coerceIn(0, 100)
                onProgress(pct)
            },
        )
        val req = Request.Builder().url(presignedUrl).put(body).build()
        s3Client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Upload failed with HTTP ${resp.code}")
            }
        }
    }

    suspend fun uploadMultipart(
        parts: List<Pair<Int, String>>,
        sourceUri: Uri,
        totalBytes: Long,
        partSizeBytes: Long,
        onProgress: suspend (Int) -> Unit,
    ): List<UploadedPartInfo> = withContext(dispatchers.io) {
        val uploaded = mutableListOf<UploadedPartInfo>()
        var cumulativeBeforePart = 0L

        for ((partNumber, partUrl) in parts.sortedBy { it.first }) {
            val offset = (partNumber - 1L) * partSizeBytes
            val partLen = minOf(partSizeBytes, totalBytes - offset)
            val body = streamingRangeBody(
                sourceUri = sourceUri,
                offset = offset,
                length = partLen,
                contentType = "application/octet-stream".toMediaType(),
                onBytesWritten = { partWritten ->
                    val pct = (((cumulativeBeforePart + partWritten) * 100L) / maxOf(1L, totalBytes))
                        .toInt()
                        .coerceIn(0, 100)
                    onProgress(pct)
                },
            )
            val req = Request.Builder().url(partUrl).put(body).build()
            s3Client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Multipart part $partNumber failed with HTTP ${resp.code}")
                }
                val eTag = resp.header("ETag")
                    ?: throw IllegalStateException("S3 response missing ETag for part $partNumber")
                uploaded.add(UploadedPartInfo(partNumber = partNumber, eTag = eTag))
            }
            cumulativeBeforePart += partLen
        }
        uploaded
    }

    private fun streamingRangeBody(
        sourceUri: Uri,
        offset: Long,
        length: Long,
        contentType: MediaType,
        onBytesWritten: suspend (Long) -> Unit,
    ): RequestBody = object : RequestBody() {
        override fun contentType(): MediaType = contentType
        override fun contentLength(): Long = length

        override fun writeTo(sink: BufferedSink) {
            val buffer = ByteArray(8 * 1024)
            var remaining = length
            var totalSent = 0L

            openStream(sourceUri).use { input ->
                skipExactly(input, offset)
                while (remaining > 0L) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = input.read(buffer, 0, toRead)
                    if (read == -1) break
                    sink.write(buffer, 0, read)
                    remaining -= read
                    totalSent += read
                    // Update progress monotonically every ~128 KB or completion without excessive callbacks.
                    if (totalSent % (128 * 1024) < buffer.size || remaining == 0L) {
                        kotlinx.coroutines.runBlocking { onBytesWritten(totalSent) }
                    }
                }
            }
        }
    }

    private fun openStream(uri: Uri): InputStream {
        return if (uri.scheme == "file") {
            FileInputStream(File(uri.path!!))
        } else {
            context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open selected file stream")
        }
    }

    private fun skipExactly(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (input.read() == -1) break
                remaining--
            }
        }
    }
}
