package com.jemon.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {

    @Test
    fun `formatTime handles zero`() {
        assertEquals("0:00", formatTime(0L))
    }

    @Test
    fun `formatTime pads seconds`() {
        assertEquals("0:05", formatTime(5_000L))
        assertEquals("0:42", formatTime(42_000L))
    }

    @Test
    fun `formatTime rolls over minutes`() {
        assertEquals("1:00", formatTime(60_000L))
        assertEquals("2:30", formatTime(150_000L))
        assertEquals("10:01", formatTime(601_000L))
    }

    @Test
    fun `formatTime uses hour format past 60 minutes`() {
        assertEquals("1:00:00", formatTime(3_600_000L))
        assertEquals("1:02:03", formatTime(3_723_000L))
    }

    @Test
    fun `formatRange joins both ends with en-dash`() {
        assertEquals("1:00 – 1:05", formatRange(60_000L, 65_000L))
    }

    @Test
    fun `formatScore is two decimals`() {
        assertEquals("0.97", formatScore(0.9712))
        assertEquals("1.00", formatScore(1.0))
        assertEquals("0.00", formatScore(0.0))
    }

    @Test
    fun `formatFileSize picks unit`() {
        assertEquals("0 B", formatFileSize(0L))
        assertEquals("512 B", formatFileSize(512L))
        assertEquals("1.0 KB", formatFileSize(1024L))
        assertEquals("1.5 MB", formatFileSize((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.0 GB", formatFileSize(2L * 1024 * 1024 * 1024))
    }

    @Test
    fun `formatDuration handles null`() {
        assertEquals("—", formatDuration(null))
    }

    @Test
    fun `formatDuration handles seconds`() {
        assertEquals("0:30", formatDuration(30.0))
        assertEquals("2:00", formatDuration(120.0))
    }

    @Test
    fun `formatCreatedAt trims to date`() {
        assertEquals("2025-05-24", formatCreatedAt("2025-05-24T14:32:11.123Z"))
        assertEquals("2025-05-24", formatCreatedAt("2025-05-24T14:32:11+00:00"))
    }

    @Test
    fun `formatCreatedAt returns input on unparseable string`() {
        assertEquals("not-a-date", formatCreatedAt("not-a-date"))
    }
}
