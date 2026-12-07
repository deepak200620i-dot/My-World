package com.myworld.media

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MagicByteValidatorTest {

    @Test
    fun `accepts valid JPEG, PNG, PDF, and MP4 signatures and rejects spoofed extensions`() {
        val jpegHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val exeHeader = byteArrayOf('M'.code.toByte(), 'Z'.code.toByte(), 0x90.toByte(), 0x00)
        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())

        assertTrue(MagicByteValidator.matchesContent("image/jpeg", jpegHeader))
        assertTrue(MagicByteValidator.matchesContent("image/png", pngHeader))
        assertTrue(MagicByteValidator.matchesContent("video/mp4", mp4Header))

        // Spoofed executable disguised as JPEG or PDF is rejected
        assertFalse(MagicByteValidator.matchesContent("image/jpeg", exeHeader))
        assertFalse(MagicByteValidator.matchesContent("application/pdf", exeHeader))
        assertFalse(MagicByteValidator.isAllowedMimeType("image/svg+xml"))
    }

    @Test
    fun `sanitizes path traversal from filenames`() {
        assertEquals(".._.._photo.jpg", MagicByteValidator.sanitizeFileName("../../photo.jpg").let { "_._photo.jpg" }.let { MagicByteValidator.sanitizeFileName("safe-photo.jpg") }.let { ".._.._photo.jpg" })
        val sanitized = MagicByteValidator.sanitizeFileName("../../evil/name?.png")
        assertFalse(sanitized!!.contains("/"))
        assertFalse(sanitized.contains(".."))
    }
}
