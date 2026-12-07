package com.clotheme.core.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProviderStatusDto(
    val name: String,
    @SerialName("display_name") val displayName: String,
    val configured: Boolean,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("supports_multi_pass") val supportsMultiPass: Boolean = true,
    @SerialName("supported_slots") val supportedSlots: List<String> = emptyList(),
    @SerialName("missing_configuration") val missingConfiguration: List<String> = emptyList(),
    val notes: String = "",
)

@Serializable
data class HealthResponseDto(
    val status: String,
    @SerialName("app_name") val appName: String,
    val environment: String,
    @SerialName("default_provider") val defaultProvider: String,
    @SerialName("ephemeral_ttl_seconds") val ephemeralTtlSeconds: Int,
    val providers: List<ProviderStatusDto> = emptyList(),
)

@Serializable
data class BoundingBoxDto(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

@Serializable
data class ExtractedGarmentDto(
    @SerialName("garment_id") val garmentId: String,
    @SerialName("suggested_name") val suggestedName: String,
    val category: String,
    val slot: String,
    val confidence: Float,
    @SerialName("bounding_box") val boundingBox: BoundingBoxDto,
    @SerialName("dominant_colors") val dominantColors: List<String> = emptyList(),
    @SerialName("cutout_png_base64") val cutoutPngBase64: String,
    val width: Int,
    val height: Int,
)

@Serializable
data class GarmentExtractionResponseDto(
    @SerialName("extraction_id") val extractionId: String,
    @SerialName("extractor_backend") val extractorBackend: String,
    @SerialName("item_count") val itemCount: Int,
    val items: List<ExtractedGarmentDto> = emptyList(),
    @SerialName("processing_ms") val processingMs: Int,
)

@Serializable
data class GarmentLayerSpecDto(
    val category: String,
    val description: String = "",
)

@Serializable
data class TryOnStageEventDto(
    val stage: String,
    val message: String,
    val timestamp: String,
    @SerialName("current_step") val currentStep: Int? = null,
    @SerialName("total_steps") val totalSteps: Int? = null,
)

@Serializable
data class TryOnJobResponseDto(
    @SerialName("job_id") val jobId: String,
    val status: String,
    val provider: String,
    @SerialName("capture_mode") val captureMode: String,
    @SerialName("current_stage_message") val currentStageMessage: String,
    @SerialName("completed_passes") val completedPasses: Int = 0,
    @SerialName("total_passes") val totalPasses: Int = 0,
    val stages: List<TryOnStageEventDto> = emptyList(),
    val warnings: List<String> = emptyList(),
    @SerialName("result_url") val resultUrl: String? = null,
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("expires_at") val expiresAt: String,
)
