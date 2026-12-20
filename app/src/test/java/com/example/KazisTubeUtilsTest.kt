package com.example

import com.example.models.FileCategory
import com.example.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KazisTubeUtilsTest {

    @Test
    fun testUrlValidation() {
        assertTrue(FormatUtils.isValidHttpUrl("https://example.com/video.mp4"))
        assertTrue(FormatUtils.isValidHttpUrl("http://example.com/audio.mp3"))
        assertFalse(FormatUtils.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(FormatUtils.isValidHttpUrl("file:///etc/passwd"))
        assertFalse(FormatUtils.isValidHttpUrl("not a url"))
        assertFalse(FormatUtils.isValidHttpUrl(""))
    }

    @Test
    fun testBrowserInputNormalization() {
        assertEquals("https://example.com", FormatUtils.normalizeBrowserInput("example.com"))
        assertEquals(
            "https://www.google.com/search?q=android%20studio",
            FormatUtils.normalizeBrowserInput("android studio")
        )
        assertEquals("https://kazismods.dev/docs", FormatUtils.normalizeBrowserInput("https://kazismods.dev/docs"))
    }

    @Test
    fun testSafeFileNameSanitization() {
        val cleaned = FormatUtils.sanitizeFileName("../../evil/path/my:video?.mp4")
        assertFalse(cleaned.contains(".."))
        assertFalse(cleaned.contains("/"))
        assertFalse(cleaned.contains(":"))
        assertTrue(cleaned.endsWith(".mp4"))
    }

    @Test
    fun testDispositionExtraction() {
        assertEquals(
            "demo_clip.mp4",
            FormatUtils.extractFileNameFromDisposition("attachment; filename=\"demo_clip.mp4\"")
        )
        assertEquals(
            "my song.mp3",
            FormatUtils.extractFileNameFromDisposition("attachment; filename*=UTF-8''my%20song.mp3")
        )
    }

    @Test
    fun testCategorization() {
        assertEquals(FileCategory.VIDEO, FormatUtils.categorize("video/mp4", "mp4"))
        assertEquals(FileCategory.AUDIO, FormatUtils.categorize("audio/mpeg", "mp3"))
        assertEquals(FileCategory.DOCUMENT, FormatUtils.categorize("application/pdf", "pdf"))
        assertEquals(FileCategory.OTHER, FormatUtils.categorize("application/zip", "zip"))
    }
}
