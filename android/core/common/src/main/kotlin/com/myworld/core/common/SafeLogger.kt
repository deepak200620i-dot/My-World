package com.myworld.core.common

import android.util.Log

/**
 * PII- and secret-redacting logger.
 * Masks JWTs, Bearer tokens, presigned URL signatures, and emails before emitting logcat lines.
 */
object SafeLogger {

    private val bearerRegex = Regex("(?i)Bearer\\s+[A-Za-z0-9._-]+")
    private val jwtRegex = Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{6,}\\b")
    private val signedParamRegex = Regex("(?i)(X-Amz-Signature|X-Amz-Credential|refreshToken|accessToken|credential)=[^&\\s\"']+")
    private val emailRegex = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

    fun redact(input: String): String {
        return input
            .replace(bearerRegex, "Bearer [REDACTED]")
            .replace(jwtRegex, "[JWT_REDACTED]")
            .replace(signedParamRegex) { m -> "${m.groupValues[1]}=[REDACTED]" }
            .replace(emailRegex, "[EMAIL_REDACTED]")
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        val safeMsg = redact(message)
        if (throwable != null) {
            Log.w(tag, "$safeMsg (${throwable::class.java.simpleName})")
        } else {
            Log.w(tag, safeMsg)
        }
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        val safeMsg = redact(message)
        if (throwable != null) {
            Log.e(tag, "$safeMsg (${throwable::class.java.simpleName})")
        } else {
            Log.e(tag, safeMsg)
        }
    }
}
