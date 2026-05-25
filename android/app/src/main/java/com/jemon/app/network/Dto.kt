package com.jemon.app.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class UploadResponseDto(
    @SerialName("video_id") val videoId: String,
    val status: String,
    @SerialName("status_url") val statusUrl: String,
)

@Serializable
data class JobStatusDto(
    @SerialName("video_id") val videoId: String,
    val status: String,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("segment_count") val segmentCount: Int = 0,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
)

@Serializable
data class VideoDto(
    val id: String,
    val filename: String,
    @SerialName("content_type") val contentType: String,
    @SerialName("size_bytes") val sizeBytes: Long,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    val status: String,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("segment_count") val segmentCount: Int = 0,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("stream_url") val streamUrl: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class SearchRequestDto(
    val query: String,
    @SerialName("top_k") val topK: Int = 10,
    @SerialName("video_id") val videoId: String? = null,
)

@Serializable
data class SearchHitDto(
    @SerialName("video_id") val videoId: String,
    @SerialName("video_title") val videoTitle: String = "",
    @SerialName("segment_index") val segmentIndex: Int,
    val start: Double,
    val end: Double,
    val score: Double,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("stream_url") val streamUrl: String,
)

@Serializable
data class SegmentDto(
    @SerialName("video_id") val videoId: String,
    @SerialName("segment_index") val segmentIndex: Int,
    val start: Double,
    val end: Double,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
)

@Serializable
data class SegmentListDto(
    @SerialName("video_id") val videoId: String,
    val segments: List<SegmentDto>,
)

@Serializable
data class SearchResponseDto(
    val query: String,
    val hits: List<SearchHitDto>,
)

@Serializable
data class HealthDto(
    val status: String,
    val embedder: String,
    @SerialName("vector_count") val vectorCount: Int,
)

// ── Query-by-clip / side-by-side comparison ──────────────────────────────

@Serializable
data class SearchByClipRequestDto(
    @SerialName("video_id") val videoId: String,
    val start: Double,
    val end: Double,
    @SerialName("top_k") val topK: Int = 10,
)

@Serializable
data class SearchByClipResponseDto(
    @SerialName("query_video_id") val queryVideoId: String,
    @SerialName("query_start") val queryStart: Double,
    @SerialName("query_end") val queryEnd: Double,
    @SerialName("clip_hits") val clipHits: List<SearchHitDto>,
    @SerialName("vjepa_hits") val vjepaHits: List<SearchHitDto>,
    @SerialName("vjepa_available") val vjepaAvailable: Boolean,
)

@Serializable
data class JudgementRequestDto(
    @SerialName("query_video_id") val queryVideoId: String,
    @SerialName("query_start") val queryStart: Double,
    @SerialName("query_end") val queryEnd: Double,
    val winner: String,
    @SerialName("shown_clip_hits") val shownClipHits: List<String>,
    @SerialName("shown_vjepa_hits") val shownVjepaHits: List<String>,
    val note: String? = null,
)

@Serializable
data class JudgementResponseDto(
    val recorded: Boolean,
    @SerialName("judgement_count") val judgementCount: Int,
)
