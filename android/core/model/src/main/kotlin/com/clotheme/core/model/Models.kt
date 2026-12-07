package com.clotheme.core.model

data class UserProfile(
    val userId: String,
    val name: String,
    val email: String = "",
    val profileImagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

data class ClothingItem(
    val clothingId: String,
    val userId: String,
    val itemName: String,
    val category: ClothingCategory,
    val imagePath: String,
    val originalImagePath: String? = null,
    val dominantColors: List<String> = emptyList(),
    val brand: String = "",
    val description: String = "",
    val collection: FashionCollection = FashionCollection.CASUAL,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class CapturedPerson(
    val captureId: String,
    val userId: String,
    val originalImagePath: String,
    val captureMode: CaptureMode = CaptureMode.FULL_BODY,
    val isVirtualModel: Boolean = false,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

data class Outfit(
    val outfitId: String,
    val userId: String,
    val outfitName: String,
    val collection: FashionCollection = FashionCollection.CASUAL,
    val items: List<ClothingItem> = emptyList(),
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class TryOnResult(
    val resultId: String,
    val userId: String,
    val captureId: String,
    val outfitId: String,
    val originalPersonPath: String,
    val generatedImagePath: String,
    val processingStatus: TryOnJobStatus,
    val providerUsed: String,
    val warnings: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class OutfitRecommendation(
    val title: String,
    val rationale: String,
    val collection: FashionCollection,
    val items: List<ClothingItem>,
    val harmonyScore: Float,
)
