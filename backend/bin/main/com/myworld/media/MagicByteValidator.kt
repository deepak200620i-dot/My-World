package com.myworld.media

/**
 * Validates actual file header bytes against allowlisted MIME types.
 * Never trusts client-supplied file extensions alone.
 */
object MagicByteValidator {

    val ALLOWED_MIME_TYPES: Set<String> = setOf(
        "image/jpeg",
        "image/png",
        "image/webp",
        "video/mp4",
        "video/webm",
        "video/quicktime",
        "audio/mp4",
        "audio/mpeg",
        "audio/ogg",
        "audio/aac",
        "audio/webm",
        "application/pdf",
        "text/plain",
    )

    fun isAllowedMimeType(mimeType: String): Boolean =
        mimeType.lowercase().trim() in ALLOWED_MIME_TYPES

    fun matchesContent(declaredMime: String, headerBytes: ByteArray): Boolean {
        val mime = declaredMime.lowercase().trim()
        if (mime !in ALLOWED_MIME_TYPES) return false
        if (headerBytes.isEmpty()) return false

        return when (mime) {
            "image/jpeg" -> headerBytes.size >= 3 &&
                headerBytes[0] == 0xFF.toByte() &&
                headerBytes[1] == 0xD8.toByte() &&
                headerBytes[2] == 0xFF.toByte()

            "image/png" -> headerBytes.size >= 8 &&
                headerBytes[0] == 0x89.toByte() &&
                headerBytes[1] == 0x50.toByte() &&
                headerBytes[2] == 0x4E.toByte() &&
                headerBytes[3] == 0x47.toByte()

            "image/webp" -> headerBytes.size >= 12 &&
                headerBytes.sliceArray(0..3).contentEquals("RIFF".toByteArray()) &&
                headerBytes.sliceArray(8..11).contentEquals("WEBP".toByteArray())

            "application/pdf" -> headerBytes.size >= 4 &&
                headerBytes.sliceArray(0..3).contentEquals("%PDF".toByteArray())

            "video/mp4", "audio/mp4", "video/quicktime" -> headerBytes.size >= 8 &&
                headerBytes.sliceArray(4..7).contentEquals("ftyp".toByteArray())

            "video/webm", "audio/webm" -> headerBytes.size >= 4 &&
                headerBytes[0] == 0x1A.toByte() &&
                headerBytes[1] == 0x45.toByte() &&
                headerBytes[2] == 0xDF.toByte() &&
                headerBytes[3] == 0xA3.toByte()

            "audio/ogg" -> headerBytes.size >= 4 &&
                headerBytes.sliceArray(0..3).contentEquals("OggS".toByteArray())

            "audio/mpeg" -> (headerBytes.size >= 3 && headerBytes.sliceArray(0..2).contentEquals("ID3".toByteArray())) ||
                (headerBytes.size >= 2 && headerBytes[0] == 0xFF.toByte() && (headerBytes[1].toInt() and 0xE0) == 0xE0)

            "audio/aac" -> headerBytes.size >= 2 &&
                headerBytes[0] == 0xFF.toByte() &&
                (headerBytes[1].toInt() and 0xF0) == 0xF0

            "text/plain" -> headerBytes.none { byte ->
                val b = byte.toInt() and 0xFF
                b == 0x00 || (b < 0x20 && b != 0x09 && b != 0x0A && b != 0x0D)
            }

            else -> false
        }
    }

    fun sanitizeFileName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace("\\", "_")
            .replace("/", "_")
            .replace("..", "_")
            .filter { it.isLetterOrDigit() || it in setOf('.', '-', '_', ' ') }
            .trim()
            .take(120)
        return cleaned.ifEmpty { null }
    }
}
