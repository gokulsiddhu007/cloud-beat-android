package com.cloudbeat.app

import com.cloudbeat.app.data.model.FormatUtils
import com.cloudbeat.app.data.model.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserAndFormatTest {

    @Test
    fun parsesSyncedLrcAndFindsActiveLine() {
        val raw = """
            [00:05.00] First line
            [00:12.50] Second line
            [01:02.25] Chorus line
        """.trimIndent()

        val parsed = LrcParser.parse(raw)
        assertTrue(parsed.isSynced)
        assertEquals(3, parsed.lines.size)
        assertEquals(5_000L, parsed.lines[0].timestampMs)
        assertEquals(12_500L, parsed.lines[1].timestampMs)
        assertEquals(62_250L, parsed.lines[2].timestampMs)

        assertEquals(-1, LrcParser.activeLineIndex(parsed.lines, 1_000L))
        assertEquals(0, LrcParser.activeLineIndex(parsed.lines, 6_000L))
        assertEquals(1, LrcParser.activeLineIndex(parsed.lines, 14_000L))
        assertEquals(2, LrcParser.activeLineIndex(parsed.lines, 63_000L))
    }

    @Test
    fun fallsBackToPlainLyricsWhenNoTimestamps() {
        val raw = "Verse one\nVerse two\n\nChorus"
        val parsed = LrcParser.parse(raw)
        assertFalse(parsed.isSynced)
        assertEquals(3, parsed.lines.size)
        assertEquals("Chorus", parsed.lines[2].text)
    }

    @Test
    fun formatsDurationBytesAndServerUrls() {
        assertEquals("0:00", FormatUtils.formatDuration(0L))
        assertEquals("3:05", FormatUtils.formatDuration(185_000L))
        assertEquals("1:02:03", FormatUtils.formatDuration(3_723_000L))

        assertEquals("512 B", FormatUtils.formatBytes(512L))
        assertEquals("2.0 KB", FormatUtils.formatBytes(2048L))
        assertEquals("1.5 MB", FormatUtils.formatBytes((1.5 * 1024 * 1024).toLong()))

        assertEquals("https://my-worker.workers.dev", FormatUtils.normalizeServerUrl("my-worker.workers.dev/"))
        assertEquals("http://10.0.2.2:8787", FormatUtils.normalizeServerUrl("  http://10.0.2.2:8787/// "))
        assertEquals("", FormatUtils.normalizeServerUrl("   "))
    }
}
