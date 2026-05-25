package com.jemon.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class JobStatusTest {

    @Test
    fun `fromWire matches lowercase names`() {
        assertEquals(JobStatus.PENDING, JobStatus.fromWire("pending"))
        assertEquals(JobStatus.PROCESSING, JobStatus.fromWire("processing"))
        assertEquals(JobStatus.READY, JobStatus.fromWire("ready"))
        assertEquals(JobStatus.FAILED, JobStatus.fromWire("failed"))
    }

    @Test
    fun `fromWire is case insensitive`() {
        assertEquals(JobStatus.READY, JobStatus.fromWire("Ready"))
        assertEquals(JobStatus.FAILED, JobStatus.fromWire("FAILED"))
    }

    @Test
    fun `fromWire returns UNKNOWN for unrecognized values`() {
        assertEquals(JobStatus.UNKNOWN, JobStatus.fromWire("done"))
        assertEquals(JobStatus.UNKNOWN, JobStatus.fromWire(""))
    }
}
