package com.clotheme.app.data

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.clotheme.core.database.CapturedPersonDao
import com.clotheme.core.database.CapturedPersonEntity
import com.clotheme.core.database.ClothingItemDao
import com.clotheme.core.database.ClothingItemEntity
import com.clotheme.core.database.OutfitDao
import com.clotheme.core.database.OutfitEntity
import com.clotheme.core.database.OutfitItemEntity
import com.clotheme.core.database.TryOnResultDao
import com.clotheme.core.database.TryOnResultEntity
import com.clotheme.core.database.UserDao
import com.clotheme.core.database.UserEntity
import com.clotheme.core.ml.OfflineGarmentProcessor
import com.clotheme.core.model.CaptureMode
import com.clotheme.core.model.CapturedPerson
import com.clotheme.core.model.ClothingCategory
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.FashionCollection
import com.clotheme.core.model.Outfit
import com.clotheme.core.model.TryOnJobStatus
import com.clotheme.core.model.TryOnResult
import com.clotheme.core.model.UserProfile
import com.clotheme.core.network.ClotheMeApi
import com.clotheme.core.network.GarmentLayerSpecDto
import com.clotheme.core.network.HealthResponseDto
import com.clotheme.core.network.SettingsRepository
import com.clotheme.core.network.TryOnJobResponseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ExtractedCandidate(
    val id: String,
    val suggestedName: String,
    val category: ClothingCategory,
    val dominantColors: List<String>,
    val cutoutFilePath: String,
    val originalFilePath: String,
    val extractedOnline: Boolean,
)

@Singleton
class ClotheMeRepository @Inject constructor(
    private val userDao: UserDao,
    private val clothingItemDao: ClothingItemDao,
    private val capturedPersonDao: CapturedPersonDao,
    private val outfitDao: OutfitDao,
    private val tryOnResultDao: TryOnResultDao,
    private val api: ClotheMeApi,
    private val json: Json,
    val imageStorage: ImageStorageManager,
    val settingsRepository: SettingsRepository,
) {
    private val defaultUserId = "local_user"

    val userProfileFlow: Flow<UserProfile> = userDao.observePrimaryUser().map { entity ->
        entity?.let {
            UserProfile(it.userId, it.name, it.email, it.profileImagePath, it.createdAt)
        } ?: UserProfile(userId = defaultUserId, name = "Style Explorer")
    }

    val wardrobeFlow: Flow<List<ClothingItem>> = clothingItemDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val capturesFlow: Flow<List<CapturedPerson>> = capturedPersonDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val tryOnResultsFlow: Flow<List<TryOnResult>> = tryOnResultDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val outfitsFlow: Flow<List<Outfit>> = outfitDao.observeAllOutfits().map { entities ->
        entities.map { entity ->
            val links = outfitDao.getOutfitItems(entity.outfitId)
            val items = clothingItemDao.getByIds(links.map { it.clothingId }).map { it.toDomain() }
            Outfit(
                outfitId = entity.outfitId,
                userId = entity.userId,
                outfitName = entity.outfitName,
                collection = runCatching { FashionCollection.valueOf(entity.collection) }
                    .getOrDefault(FashionCollection.CASUAL),
                items = items,
                isFavorite = entity.isFavorite,
                createdAt = entity.createdAt,
            )
        }
    }

    suspend fun ensureLocalUserExists() {
        if (userDao.getPrimaryUser() == null) {
            userDao.upsert(UserEntity(userId = defaultUserId, name = "Style Explorer"))
        }
    }

    suspend fun updateUserProfile(name: String, email: String) {
        val current = userDao.getPrimaryUser()
        userDao.upsert(
            UserEntity(
                userId = current?.userId ?: defaultUserId,
                name = name.trim().ifBlank { "Style Explorer" },
                email = email.trim(),
                profileImagePath = current?.profileImagePath,
                createdAt = current?.createdAt ?: System.currentTimeMillis(),
            ),
        )
    }

    suspend fun checkBackendHealth(): Result<HealthResponseDto> = runCatching {
        api.getHealth()
    }

    /**
     * Hybrid garment extraction: calls FastAPI multi-garment AI extraction first,
     * and gracefully falls back to on-device offline cutout + color extraction if offline.
     */
    suspend fun importAndExtractGarments(sourceUri: Uri): Result<List<ExtractedCandidate>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val originalFile = imageStorage.copyUriToWardrobeOriginal(sourceUri)
                val uploadBytes = imageStorage.compressForUpload(originalFile, 1024)

                val remoteResult = runCatching {
                    val part = MultipartBody.Part.createFormData(
                        "image",
                        originalFile.name,
                        uploadBytes.toRequestBody("image/png".toMediaType()),
                    )
                    api.extractGarments(part)
                }.getOrNull()

                if (remoteResult != null && remoteResult.items.isNotEmpty()) {
                    remoteResult.items.map { dto ->
                        val cutoutBytes = Base64.decode(dto.cutoutPngBase64, Base64.DEFAULT)
                        val cutoutFile = imageStorage.savePngBytesToWardrobe(cutoutBytes, dto.garmentId)
                        ExtractedCandidate(
                            id = dto.garmentId,
                            suggestedName = dto.suggestedName,
                            category = ClothingCategory.fromApiValue(dto.category),
                            dominantColors = dto.dominantColors,
                            cutoutFilePath = cutoutFile.absolutePath,
                            originalFilePath = originalFile.absolutePath,
                            extractedOnline = true,
                        )
                    }
                } else {
                    // Offline fallback: on-device foreground cutout + dominant color extraction
                    val bitmap = BitmapFactory.decodeFile(originalFile.absolutePath)
                        ?: throw IllegalStateException("Could not decode imported garment image.")
                    val offline = OfflineGarmentProcessor.extractForegroundCutout(bitmap)
                    val cutoutFile = imageStorage.saveBitmapToWardrobe(offline.cutoutBitmap, "offline")
                    listOf(
                        ExtractedCandidate(
                            id = "offline_${UUID.randomUUID().toString().take(8)}",
                            suggestedName = "Imported Garment",
                            category = ClothingCategory.TSHIRT,
                            dominantColors = offline.dominantColors,
                            cutoutFilePath = cutoutFile.absolutePath,
                            originalFilePath = originalFile.absolutePath,
                            extractedOnline = false,
                        ),
                    )
                }
            }
        }

    suspend fun saveClothingItems(items: List<ClothingItem>) {
        clothingItemDao.upsertAll(items.map { it.toEntity() })
    }

    suspend fun updateClothingItem(item: ClothingItem) {
        clothingItemDao.upsert(item.toEntity())
    }

    suspend fun toggleClothingFavorite(clothingId: String, favorite: Boolean) {
        clothingItemDao.setFavorite(clothingId, favorite)
    }

    suspend fun deleteClothingItem(item: ClothingItem) {
        clothingItemDao.deleteById(item.clothingId)
        imageStorage.deleteFileQuietly(item.imagePath)
    }

    suspend fun registerCapturedPerson(
        file: File,
        mode: CaptureMode,
        isVirtualModel: Boolean = false,
        label: String = "",
    ): CapturedPerson {
        val person = CapturedPerson(
            captureId = "cap_${UUID.randomUUID().toString().take(10)}",
            userId = defaultUserId,
            originalImagePath = file.absolutePath,
            captureMode = mode,
            isVirtualModel = isVirtualModel,
            label = label.ifBlank { if (isVirtualModel) "Virtual Model" else "Captured Photo" },
        )
        capturedPersonDao.upsert(person.toEntity())
        return person
    }

    suspend fun deleteCapturedPerson(capture: CapturedPerson) {
        capturedPersonDao.deleteById(capture.captureId)
        imageStorage.deleteFileQuietly(capture.originalImagePath)
    }

    suspend fun saveOutfit(
        name: String,
        collection: FashionCollection,
        items: List<ClothingItem>,
    ): Outfit {
        val outfitId = "out_${UUID.randomUUID().toString().take(10)}"
        val entity = OutfitEntity(
            outfitId = outfitId,
            userId = defaultUserId,
            outfitName = name.ifBlank { "Curated Look" },
            collection = collection.name,
        )
        outfitDao.upsertOutfit(entity)
        outfitDao.insertOutfitItems(
            items.map {
                OutfitItemEntity(
                    outfitId = outfitId,
                    clothingId = it.clothingId,
                    clothingPosition = it.category.slot.apiValue,
                )
            },
        )
        return Outfit(
            outfitId = outfitId,
            userId = defaultUserId,
            outfitName = entity.outfitName,
            collection = collection,
            items = items,
        )
    }

    /**
     * Submits a real Virtual Try-On job to the FastAPI backend, polls real stage updates,
     * downloads the generated PNG on completion, and persists the TryOnResult in Room.
     */
    suspend fun runVirtualTryOn(
        capture: CapturedPerson,
        selectedItems: List<ClothingItem>,
        onJobUpdate: (TryOnJobResponseDto) -> Unit,
        onJobCreated: (String) -> Unit,
    ): Result<TryOnResult> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = settingsRepository.getSnapshot()
            val personFile = File(capture.originalImagePath)
            val personBytes = imageStorage.compressForUpload(personFile, 1024)
            val personPart = MultipartBody.Part.createFormData(
                "person_image",
                personFile.name,
                personBytes.toRequestBody("image/jpeg".toMediaType()),
            )

            val sortedItems = selectedItems.sortedBy { it.category.slot.layerOrder }
            val garmentParts = sortedItems.mapIndexed { index, item ->
                val file = File(item.imagePath)
                val bytes = imageStorage.compressForUpload(file, 1024)
                MultipartBody.Part.createFormData(
                    "garment_images",
                    "garment_${index}.png",
                    bytes.toRequestBody("image/png".toMediaType()),
                )
            }

            val metaJson = json.encodeToString(
                sortedItems.map {
                    GarmentLayerSpecDto(
                        category = it.category.apiValue,
                        description = it.description.ifBlank { it.itemName },
                    )
                },
            )
            val metaBody = metaJson.toRequestBody("application/json".toMediaType())
            val modeBody = capture.captureMode.apiValue.toRequestBody("text/plain".toMediaType())
            val providerBody = prefs.preferredProvider
                .takeIf { it.isNotBlank() }
                ?.toRequestBody("text/plain".toMediaType())

            var job = api.submitTryOnJob(
                personImage = personPart,
                garmentImages = garmentParts,
                garmentMetadata = metaBody,
                captureMode = modeBody,
                provider = providerBody,
            )
            onJobCreated(job.jobId)
            onJobUpdate(job)

            while (!TryOnJobStatus.fromApiValue(job.status).isTerminal) {
                delay(1500L)
                job = api.getTryOnJob(job.jobId)
                onJobUpdate(job)
            }

            val finalStatus = TryOnJobStatus.fromApiValue(job.status)
            if (finalStatus != TryOnJobStatus.COMPLETED) {
                throw IllegalStateException(
                    job.errorMessage ?: "Virtual try-on ended with status: ${finalStatus.label}",
                )
            }

            val imageBytes = api.downloadTryOnResult(job.jobId).bytes()
            val resultId = "res_${UUID.randomUUID().toString().take(10)}"
            val savedFile = imageStorage.saveResultBytes(imageBytes, resultId)

            // Save associated outfit record
            val outfit = saveOutfit(
                name = sortedItems.joinToString(" + ") { it.itemName }.take(48),
                collection = sortedItems.firstOrNull()?.collection ?: FashionCollection.CASUAL,
                items = sortedItems,
            )

            val result = TryOnResult(
                resultId = resultId,
                userId = defaultUserId,
                captureId = capture.captureId,
                outfitId = outfit.outfitId,
                originalPersonPath = capture.originalImagePath,
                generatedImagePath = savedFile.absolutePath,
                processingStatus = TryOnJobStatus.COMPLETED,
                providerUsed = job.provider,
                warnings = job.warnings,
            )
            tryOnResultDao.upsert(result.toEntity())

            // Privacy cleanup on backend immediately after downloading result
            runCatching { api.deleteTryOnJob(job.jobId) }

            if (prefs.autoDeleteCapturesAfterTryOn && !capture.isVirtualModel) {
                capturedPersonDao.deleteById(capture.captureId)
            }

            result
        }
    }

    suspend fun cancelBackendJob(jobId: String) {
        runCatching { api.deleteTryOnJob(jobId) }
    }

    suspend fun toggleResultFavorite(resultId: String, favorite: Boolean) {
        tryOnResultDao.setFavorite(resultId, favorite)
    }

    suspend fun deleteTryOnResult(result: TryOnResult) {
        tryOnResultDao.deleteById(result.resultId)
        imageStorage.deleteFileQuietly(result.generatedImagePath)
    }

    suspend fun deleteAllPersonalData() {
        tryOnResultDao.deleteAll()
        outfitDao.deleteAll()
        capturedPersonDao.deleteAll()
        clothingItemDao.deleteAll()
        userDao.deleteAll()
        imageStorage.wipeAllAppImages()
        ensureLocalUserExists()
    }
}

private fun ClothingItemEntity.toDomain() = ClothingItem(
    clothingId = clothingId,
    userId = userId,
    itemName = itemName,
    category = ClothingCategory.fromApiValue(category),
    imagePath = imagePath,
    originalImagePath = originalImagePath,
    dominantColors = dominantColorsCsv.split(",").filter { it.isNotBlank() },
    brand = brand,
    description = description,
    collection = runCatching { FashionCollection.valueOf(collection) }
        .getOrDefault(FashionCollection.CASUAL),
    isFavorite = isFavorite,
    createdAt = createdAt,
)

private fun ClothingItem.toEntity() = ClothingItemEntity(
    clothingId = clothingId,
    userId = userId,
    itemName = itemName,
    category = category.apiValue,
    imagePath = imagePath,
    originalImagePath = originalImagePath,
    dominantColorsCsv = dominantColors.joinToString(","),
    brand = brand,
    description = description,
    collection = collection.name,
    isFavorite = isFavorite,
    createdAt = createdAt,
)

private fun CapturedPersonEntity.toDomain() = CapturedPerson(
    captureId = captureId,
    userId = userId,
    originalImagePath = originalImagePath,
    captureMode = if (captureMode == "upper_body") CaptureMode.UPPER_BODY else CaptureMode.FULL_BODY,
    isVirtualModel = isVirtualModel,
    label = label,
    createdAt = createdAt,
)

private fun CapturedPerson.toEntity() = CapturedPersonEntity(
    captureId = captureId,
    userId = userId,
    originalImagePath = originalImagePath,
    captureMode = captureMode.apiValue,
    isVirtualModel = isVirtualModel,
    label = label,
    createdAt = createdAt,
)

private fun TryOnResultEntity.toDomain() = TryOnResult(
    resultId = resultId,
    userId = userId,
    captureId = captureId,
    outfitId = outfitId,
    originalPersonPath = originalPersonPath,
    generatedImagePath = generatedImagePath,
    processingStatus = TryOnJobStatus.fromApiValue(processingStatus),
    providerUsed = providerUsed,
    warnings = warningsPipeDelimited.split("|").filter { it.isNotBlank() },
    isFavorite = isFavorite,
    createdAt = createdAt,
)

private fun TryOnResult.toEntity() = TryOnResultEntity(
    resultId = resultId,
    userId = userId,
    captureId = captureId,
    outfitId = outfitId,
    originalPersonPath = originalPersonPath,
    generatedImagePath = generatedImagePath,
    processingStatus = processingStatus.apiValue,
    providerUsed = providerUsed,
    warningsPipeDelimited = warnings.joinToString("|"),
    isFavorite = isFavorite,
    createdAt = createdAt,
)
