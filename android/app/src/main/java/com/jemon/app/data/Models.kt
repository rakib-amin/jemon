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

/** Two-sided result of /search/by-clip. */
data class CompareResults(
    val queryVideoId: String,
    val queryStartMs: Long,
    val queryEndMs: Long,
    val clipHits: List<SearchHit>,
    val vjepaHits: List<SearchHit>,
    val vjepaAvailable: Boolean,
)

/** Winner the user picked in the side-by-side comparison. */
enum class JudgementWinner(val wire: String) {
    CLIP("clip"),
    VJEPA("vjepa"),
    TIE("tie"),
    NEITHER("neither"),
}
