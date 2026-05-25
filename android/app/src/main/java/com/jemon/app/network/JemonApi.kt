package com.jemon.app.network

import okhttp3.MultipartBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path

interface JemonApi {

    @GET("health")
    suspend fun health(): HealthDto

    @GET("videos")
    suspend fun listVideos(): List<VideoDto>

    @GET("videos/{id}")
    suspend fun getVideo(@Path("id") id: String): VideoDto

    @DELETE("videos/{id}")
    suspend fun deleteVideo(@Path("id") id: String)

    @Multipart
    @POST("videos")
    suspend fun upload(@Part file: MultipartBody.Part): UploadResponseDto

    @GET("jobs/{id}")
    suspend fun jobStatus(@Path("id") id: String): JobStatusDto

    @POST("search")
    suspend fun search(@Body request: SearchRequestDto): SearchResponseDto

    @POST("search/by-clip")
    suspend fun searchByClip(@Body request: SearchByClipRequestDto): SearchByClipResponseDto

    @POST("search/judgement")
    suspend fun recordJudgement(@Body request: JudgementRequestDto): JudgementResponseDto

    @GET("videos/{id}/segments")
    suspend fun listSegments(@Path("id") id: String): SegmentListDto
}
