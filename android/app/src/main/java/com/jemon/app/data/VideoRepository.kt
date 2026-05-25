package com.jemon.app.data

import android.content.ContentResolver
import android.net.Uri
import com.jemon.app.network.ApiClientFactory
import com.jemon.app.network.JemonApi
import com.jemon.app.network.JudgementRequestDto
import com.jemon.app.network.SearchByClipRequestDto
import com.jemon.app.network.SearchHitDto
import com.jemon.app.network.SearchRequestDto
import com.jemon.app.network.VideoDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.first
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.FileOutputStream

class VideoRepository(
    private val settingsStore: SettingsStore,
    private val apiFactory: ApiClientFactory,
    private val contentResolver: ContentResolver,
    private val pollIntervalMs: Long = 2_000,
) {

    private suspend fun api(): JemonApi {
        val base = settingsStore.baseUrl.first()
        return apiFactory.build(base)
    }

    suspend fun health() = api().health()

    suspend fun listVideos(): List<Video> = api().listVideos().map { it.toDomain() }

    suspend fun deleteVideo(id: String) = api().deleteVideo(id)

    suspend fun search(query: String, topK: Int = 10, videoId: String? = null): SearchResults {
        val resp = api().search(SearchRequestDto(query = query, topK = topK, videoId = videoId))
        return SearchResults(
            query = resp.query,
            hits = resp.hits.map {
                SearchHit(
                    videoId = it.videoId,
                    videoTitle = it.videoTitle.ifBlank { it.videoId },
                    segmentIndex = it.segmentIndex,
                    startMs = (it.start * 1000).toLong(),
                    endMs = (it.end * 1000).toLong(),
                    score = it.score,
                    thumbnailUrl = it.thumbnailUrl,
                    streamUrl = it.streamUrl,
                )
            },
        )
    }

    suspend fun compareByClip(
        videoId: String,
        startMs: Long,
        endMs: Long,
        topK: Int = 10,
    ): CompareResults {
        val resp = api().searchByClip(
            SearchByClipRequestDto(
                videoId = videoId,
                start = startMs / 1000.0,
                end = endMs / 1000.0,
                topK = topK,
            ),
        )
        return CompareResults(
            queryVideoId = resp.queryVideoId,
            queryStartMs = (resp.queryStart * 1000).toLong(),
            queryEndMs = (resp.queryEnd * 1000).toLong(),
            clipHits = resp.clipHits.map { it.toDomain() },
            vjepaHits = resp.vjepaHits.map { it.toDomain() },
            vjepaAvailable = resp.vjepaAvailable,
        )
    }

    suspend fun recordJudgement(
        queryVideoId: String,
        queryStartMs: Long,
        queryEndMs: Long,
        winner: JudgementWinner,
        shownClipHits: List<String>,
        shownVjepaHits: List<String>,
        note: String? = null,
    ): Int {
        val resp = api().recordJudgement(
            JudgementRequestDto(
                queryVideoId = queryVideoId,
                queryStart = queryStartMs / 1000.0,
                queryEnd = queryEndMs / 1000.0,
                winner = winner.wire,
                shownClipHits = shownClipHits,
                shownVjepaHits = shownVjepaHits,
                note = note,
            ),
        )
        return resp.judgementCount
    }

    private fun SearchHitDto.toDomain(): SearchHit = SearchHit(
        videoId = videoId,
        videoTitle = videoTitle.ifBlank { videoId },
        segmentIndex = segmentIndex,
        startMs = (start * 1000).toLong(),
        endMs = (end * 1000).toLong(),
        score = score,
        thumbnailUrl = thumbnailUrl,
        streamUrl = streamUrl,
    )

    suspend fun listSegments(videoId: String): List<Segment> {
        val resp = api().listSegments(videoId)
        return resp.segments.map {
            Segment(
                videoId = it.videoId,
                segmentIndex = it.segmentIndex,
                startMs = (it.start * 1000).toLong(),
                endMs = (it.end * 1000).toLong(),
                thumbnailUrl = it.thumbnailUrl,
            )
        }
    }

    suspend fun getVideo(videoId: String): Video {
        return api().getVideo(videoId).toDomain()
    }

    /**
     * Upload a local video (via content URI) and emit progress updates until indexing
     * finishes or fails.
     */
    fun upload(uri: Uri, displayName: String, mimeType: String): Flow<UploadProgress> = flow {
        emit(UploadProgress.Preparing)
        val temp = File.createTempFile("upload_", "_${displayName.takeLast(40)}")
        try {
            contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Could not open input stream for $uri" }
                FileOutputStream(temp).use { output -> input.copyTo(output) }
            }

            emit(UploadProgress.Uploading)
            val media = mimeType.toMediaTypeOrNull() ?: "video/mp4".toMediaTypeOrNull()
            val part = MultipartBody.Part.createFormData(
                name = "file",
                filename = displayName,
                body = temp.asRequestBody(media),
            )
            val resp = api().upload(part)
            emit(UploadProgress.Queued(resp.videoId))

            // Poll job status until it leaves PROCESSING/PENDING.
            while (true) {
                val status = api().jobStatus(resp.videoId)
                when (JobStatus.fromWire(status.status)) {
                    JobStatus.PENDING, JobStatus.PROCESSING -> {
                        emit(UploadProgress.Indexing(resp.videoId))
                        delay(pollIntervalMs)
                    }
                    JobStatus.READY -> {
                        emit(UploadProgress.Ready(resp.videoId, status.segmentCount))
                        return@flow
                    }
                    JobStatus.FAILED -> {
                        emit(UploadProgress.Failed(resp.videoId, status.errorMessage ?: "Unknown error"))
                        return@flow
                    }
                    JobStatus.UNKNOWN -> {
                        emit(UploadProgress.Failed(resp.videoId, "Unknown server status: ${status.status}"))
                        return@flow
                    }
                }
            }
        } finally {
            runCatching { temp.delete() }
        }
    }

    private fun VideoDto.toDomain(): Video = Video(
        id = id,
        filename = filename,
        status = JobStatus.fromWire(status),
        errorMessage = errorMessage,
        durationSeconds = durationSeconds,
        segmentCount = segmentCount,
        sizeBytes = sizeBytes,
        createdAt = createdAt,
        thumbnailUrl = thumbnailUrl,
        streamUrl = streamUrl,
    )
}

sealed interface UploadProgress {
    data object Preparing : UploadProgress
    data object Uploading : UploadProgress
    data class Queued(val videoId: String) : UploadProgress
    data class Indexing(val videoId: String) : UploadProgress
    data class Ready(val videoId: String, val segmentCount: Int) : UploadProgress
    data class Failed(val videoId: String, val message: String) : UploadProgress
}
