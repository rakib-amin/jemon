package com.jemon.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeScreenTest {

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
}
