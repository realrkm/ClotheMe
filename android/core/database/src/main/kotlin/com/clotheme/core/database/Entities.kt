package com.clotheme.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val userId: String,
    val name: String,
    val email: String = "",
    val profileImagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "clothing_items",
    indices = [Index("userId"), Index("category"), Index("collection")],
)
data class ClothingItemEntity(
    @PrimaryKey val clothingId: String,
    val userId: String,
    val itemName: String,
    val category: String,
    val imagePath: String,
    val originalImagePath: String? = null,
    val dominantColorsCsv: String = "",
    val brand: String = "",
    val description: String = "",
    val collection: String = "CASUAL",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "captured_persons",
    indices = [Index("userId")],
)
data class CapturedPersonEntity(
    @PrimaryKey val captureId: String,
    val userId: String,
    val originalImagePath: String,
    val captureMode: String = "full_body",
    val isVirtualModel: Boolean = false,
    val label: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "outfits",
    indices = [Index("userId")],
)
data class OutfitEntity(
    @PrimaryKey val outfitId: String,
    val userId: String,
    val outfitName: String,
    val collection: String = "CASUAL",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "outfit_items",
    foreignKeys = [
        ForeignKey(
            entity = OutfitEntity::class,
            parentColumns = ["outfitId"],
            childColumns = ["outfitId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ClothingItemEntity::class,
            parentColumns = ["clothingId"],
            childColumns = ["clothingId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("outfitId"), Index("clothingId")],
)
data class OutfitItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val outfitId: String,
    val clothingId: String,
    val clothingPosition: String,
)

@Entity(
    tableName = "try_on_results",
    indices = [Index("userId"), Index("captureId"), Index("outfitId")],
)
data class TryOnResultEntity(
    @PrimaryKey val resultId: String,
    val userId: String,
    val captureId: String,
    val outfitId: String,
    val originalPersonPath: String,
    val generatedImagePath: String,
    val processingStatus: String,
    val providerUsed: String,
    val warningsPipeDelimited: String = "",
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)
