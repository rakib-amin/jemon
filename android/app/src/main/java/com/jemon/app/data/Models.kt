package com.jemon.app.data

enum class JobStatus(val wire: String) {
    PENDING("pending"),
    PROCESSING("processing"),
    READY("ready"),
    FAILED("failed"),
    UNKNOWN("");

    companion object {
        fun fromWire(s: String): JobStatus =
            entries.firstOrNull { it.wire.equals(s, ignoreCase = true) } ?: UNKNOWN
    }
}

data class Video(
    val id: String,
    val filename: String,
    val status: JobStatus,
    val errorMessage: String?,
    val durationSeconds: Double?,
    val segmentCount: Int,
    val sizeBytes: Long,
    val createdAt: String,
    val thumbnailUrl: String?,
    val streamUrl: String,
)

data class SearchHit(
    val videoId: String,
    val videoTitle: String,
    val segmentIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val score: Double,
    val thumbnailUrl: String?,
    val streamUrl: String,
)

data class SearchResults(
    val query: String,
    val hits: List<SearchHit>,
)

data class Segment(
    val videoId: String,
    val segmentIndex: Int,
    val startMs: Long,
    val endMs: Long,
    val thumbnailUrl: String?,
)
