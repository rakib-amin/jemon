package com.jemon.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UploadProgressTest {

    @Test
    fun `progress states are exhaustive`() {
        // Compile-time exhaustiveness check via when() over sealed interface.
        val cases: List<UploadProgress> = listOf(
            UploadProgress.Preparing,
            UploadProgress.Uploading,
            UploadProgress.Queued("v"),
            UploadProgress.Indexing("v"),
            UploadProgress.Ready("v", 5),
            UploadProgress.Failed("v", "boom"),
        )
        val labels = cases.map {
            when (it) {
                UploadProgress.Preparing -> "preparing"
                UploadProgress.Uploading -> "uploading"
                is UploadProgress.Queued -> "queued:${it.videoId}"
                is UploadProgress.Indexing -> "indexing:${it.videoId}"
                is UploadProgress.Ready -> "ready:${it.segmentCount}"
                is UploadProgress.Failed -> "failed:${it.message}"
            }
        }
        assertEquals(6, labels.size)
        assertTrue(labels.all { it.isNotBlank() })
    }
}
