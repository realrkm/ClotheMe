package com.clotheme.core.network

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface ClotheMeApi {
    @GET("health")
    suspend fun getHealth(): HealthResponseDto

    @GET("api/v1/providers")
    suspend fun getProviders(): List<ProviderStatusDto>

    @Multipart
    @POST("api/v1/garments/extract")
    suspend fun extractGarments(
        @Part image: MultipartBody.Part,
        @Query("max_items") maxItems: Int = 8,
    ): GarmentExtractionResponseDto

    @Multipart
    @POST("api/v1/tryon/jobs")
    suspend fun submitTryOnJob(
        @Part personImage: MultipartBody.Part,
        @Part garmentImages: List<MultipartBody.Part>,
        @Part("garment_metadata") garmentMetadata: RequestBody,
        @Part("capture_mode") captureMode: RequestBody,
        @Part("provider") provider: RequestBody? = null,
    ): TryOnJobResponseDto

    @GET("api/v1/tryon/jobs/{jobId}")
    suspend fun getTryOnJob(@Path("jobId") jobId: String): TryOnJobResponseDto

    @GET("api/v1/tryon/jobs/{jobId}/result")
    suspend fun downloadTryOnResult(@Path("jobId") jobId: String): ResponseBody

    @DELETE("api/v1/tryon/jobs/{jobId}")
    suspend fun deleteTryOnJob(@Path("jobId") jobId: String): ResponseBody
}
