package com.myworld.core.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeLoggerTest {

    @Test
    fun `redact masks bearer tokens, JWTs, presigned S3 params, and emails`() {
        val sample = "Failed auth Bearer abc.def.ghi for alice@example.com with eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NSJ9.sig123456 and X-Amz-Signature=deadbeef123&refreshToken=secret_rt"
        val cleaned = SafeLogger.redact(sample)

        assertFalse(cleaned.contains("abc.def.ghi"))
        assertFalse(cleaned.contains("alice@example.com"))
        assertFalse(cleaned.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(cleaned.contains("deadbeef123"))
        assertFalse(cleaned.contains("secret_rt"))
        assertTrue(cleaned.contains("[REDACTED]"))
        assertTrue(cleaned.contains("[EMAIL_REDACTED]"))
        assertTrue(cleaned.contains("[JWT_REDACTED]"))
    }
}
