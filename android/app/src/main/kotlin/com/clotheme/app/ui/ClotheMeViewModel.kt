package com.clotheme.app.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.clotheme.app.data.ClotheMeRepository
import com.clotheme.app.data.ExtractedCandidate
import com.clotheme.core.ml.ColorHarmonyEngine
import com.clotheme.core.model.CaptureMode
import com.clotheme.core.model.CapturedPerson
import com.clotheme.core.model.ClothingCategory
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.FashionCollection
import com.clotheme.core.model.Outfit
import com.clotheme.core.model.OutfitRecommendation
import com.clotheme.core.model.TryOnJobStatus
import com.clotheme.core.model.TryOnResult
import com.clotheme.core.model.UserProfile
import com.clotheme.core.network.AppPreferences
import com.clotheme.core.network.HealthResponseDto
import com.clotheme.core.network.TryOnJobResponseDto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject

data class ExtractionUiState(
    val isExtracting: Boolean = false,
    val candidates: List<ExtractedCandidate> = emptyList(),
    val error: String? = null,
    val infoBanner: String? = null,
)

data class ProcessingUiState(
    val isRunning: Boolean = false,
    val jobId: String? = null,
    val status: TryOnJobStatus = TryOnJobStatus.QUEUED,
    val currentMessage: String = "Preparing virtual try-on...",
    val completedPasses: Int = 0,
    val totalPasses: Int = 0,
    val stageLogs: List<String> = emptyList(),
    val errorMessage: String? = null,
    val completedResult: TryOnResult? = null,
)

@HiltViewModel
class ClotheMeViewModel @Inject constructor(
    val repository: ClotheMeRepository,
) : ViewModel() {

    val userProfile: StateFlow<UserProfile> = repository.userProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserProfile("local_user", "Style Explorer"))

    val wardrobe: StateFlow<List<ClothingItem>> = repository.wardrobeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val captures: StateFlow<List<CapturedPerson>> = repository.capturesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val tryOnResults: StateFlow<List<TryOnResult>> = repository.tryOnResultsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val outfits: StateFlow<List<Outfit>> = repository.outfitsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val preferences: StateFlow<AppPreferences> = repository.settingsRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppPreferences())

    val recommendations: StateFlow<List<OutfitRecommendation>> = wardrobe
        .map { ColorHarmonyEngine.recommendOutfits(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _activeCapture = MutableStateFlow<CapturedPerson?>(null)
    val activeCapture: StateFlow<CapturedPerson?> = _activeCapture.asStateFlow()

    private val _selectedOutfitItems = MutableStateFlow<List<ClothingItem>>(emptyList())
    val selectedOutfitItems: StateFlow<List<ClothingItem>> = _selectedOutfitItems.asStateFlow()

    private val _extractionState = MutableStateFlow(ExtractionUiState())
    val extractionState: StateFlow<ExtractionUiState> = _extractionState.asStateFlow()

    private val _processingState = MutableStateFlow(ProcessingUiState())
    val processingState: StateFlow<ProcessingUiState> = _processingState.asStateFlow()

    private val _activeResult = MutableStateFlow<TryOnResult?>(null)
    val activeResult: StateFlow<TryOnResult?> = _activeResult.asStateFlow()

    private val _backendHealth = MutableStateFlow<Result<HealthResponseDto>?>(null)
    val backendHealth: StateFlow<Result<HealthResponseDto>?> = _backendHealth.asStateFlow()

    private val _pendingSharedImageUri = MutableStateFlow<Uri?>(null)
    val pendingSharedImageUri: StateFlow<Uri?> = _pendingSharedImageUri.asStateFlow()

    private var activeTryOnJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureLocalUserExists()
        }
    }

    fun onSharedImageReceived(uri: Uri) {
        _pendingSharedImageUri.value = uri
    }

    fun consumeSharedImageUri(): Uri? {
        val current = _pendingSharedImageUri.value
        _pendingSharedImageUri.value = null
        return current
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun extractFromUri(uri: Uri) {
        viewModelScope.launch {
            _extractionState.value = ExtractionUiState(isExtracting = true)
            val result = repository.importAndExtractGarments(uri)
            result.fold(
                onSuccess = { items ->
                    val modeMsg = if (items.firstOrNull()?.extractedOnline == true) {
                        "AI detected ${items.size} garment(s) with transparent backgrounds."
                    } else {
                        "Offline cutout complete. Review category and name before saving."
                    }
                    _extractionState.value = ExtractionUiState(
                        isExtracting = false,
                        candidates = items,
                        infoBanner = modeMsg,
                    )
                },
                onFailure = { err ->
                    _extractionState.value = ExtractionUiState(
                        isExtracting = false,
                        error = err.message ?: "Failed to process clothing image.",
                    )
                },
            )
        }
    }

    fun updateCandidate(
        candidateId: String,
        name: String? = null,
        category: ClothingCategory? = null,
    ) {
        _extractionState.value = _extractionState.value.copy(
            candidates = _extractionState.value.candidates.map { c ->
                if (c.id == candidateId) {
                    c.copy(
                        suggestedName = name ?: c.suggestedName,
                        category = category ?: c.category,
                    )
                } else {
                    c
                }
            },
        )
    }

    fun removeCandidate(candidateId: String) {
        _extractionState.value = _extractionState.value.copy(
            candidates = _extractionState.value.candidates.filterNot { it.id == candidateId },
        )
    }

    fun saveExtractedCandidates(
        collection: FashionCollection,
        brand: String,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            val items = _extractionState.value.candidates.map { c ->
                ClothingItem(
                    clothingId = "cl_${UUID.randomUUID().toString().take(10)}",
                    userId = userProfile.value.userId,
                    itemName = c.suggestedName.trim().ifBlank { c.category.displayName },
                    category = c.category,
                    imagePath = c.cutoutFilePath,
                    originalImagePath = c.originalFilePath,
                    dominantColors = c.dominantColors,
                    brand = brand.trim(),
                    collection = collection,
                )
            }
            repository.saveClothingItems(items)
            _extractionState.value = ExtractionUiState()
            onSaved()
        }
    }

    fun clearExtraction() {
        _extractionState.value = ExtractionUiState()
    }

    fun toggleClothingFavorite(item: ClothingItem) {
        viewModelScope.launch {
            repository.toggleClothingFavorite(item.clothingId, !item.isFavorite)
        }
    }

    fun updateClothingItem(item: ClothingItem) {
        viewModelScope.launch {
            repository.updateClothingItem(item)
        }
    }

    fun deleteClothingItem(item: ClothingItem) {
        viewModelScope.launch {
            repository.deleteClothingItem(item)
            _selectedOutfitItems.value = _selectedOutfitItems.value.filterNot { it.clothingId == item.clothingId }
        }
    }

    fun registerCaptureAndSelect(
        file: File,
        mode: CaptureMode,
        isVirtualModel: Boolean = false,
        label: String = "",
        preselectedGarment: ClothingItem? = null,
        onReady: () -> Unit,
    ) {
        viewModelScope.launch {
            val capture = repository.registerCapturedPerson(file, mode, isVirtualModel, label)
            _activeCapture.value = capture
            if (preselectedGarment != null) {
                setSelectedOutfitItems(listOf(preselectedGarment))
            }
            onReady()
        }
    }

    fun importPersonUri(
        uri: Uri,
        mode: CaptureMode,
        isVirtualModel: Boolean = false,
        label: String = "",
        onReady: () -> Unit,
    ) {
        viewModelScope.launch {
            val file = repository.imageStorage.copyUriToLocalCapture(
                uri,
                prefix = if (isVirtualModel) "vmodel" else "person",
            )
            val capture = repository.registerCapturedPerson(file, mode, isVirtualModel, label)
            _activeCapture.value = capture
            onReady()
        }
    }

    fun selectExistingCapture(capture: CapturedPerson) {
        _activeCapture.value = capture
    }

    fun toggleOutfitGarment(item: ClothingItem) {
        val current = _selectedOutfitItems.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.clothingId == item.clothingId }
        if (existingIdx >= 0) {
            current.removeAt(existingIdx)
        } else {
            // Replace any garment occupying the same physical slot so outfits stay coherent
            current.removeAll { it.category.slot == item.category.slot }
            current.add(item)
        }
        _selectedOutfitItems.value = current.sortedBy { it.category.slot.layerOrder }
    }

    fun setSelectedOutfitItems(items: List<ClothingItem>) {
        _selectedOutfitItems.value = items.sortedBy { it.category.slot.layerOrder }
    }

    fun startTryOn(onNavigateToProcessing: () -> Unit) {
        val capture = _activeCapture.value ?: return
        val items = _selectedOutfitItems.value
        if (items.isEmpty()) return

        activeTryOnJob?.cancel()
        _processingState.value = ProcessingUiState(
            isRunning = true,
            status = TryOnJobStatus.QUEUED,
            currentMessage = "Submitting outfit to AI Try-On Engine...",
            totalPasses = items.size,
        )
        onNavigateToProcessing()

        activeTryOnJob = viewModelScope.launch {
            val res = repository.runVirtualTryOn(
                capture = capture,
                selectedItems = items,
                onJobCreated = { jid ->
                    _processingState.value = _processingState.value.copy(jobId = jid)
                },
                onJobUpdate = { dto: TryOnJobResponseDto ->
                    _processingState.value = _processingState.value.copy(
                        status = TryOnJobStatus.fromApiValue(dto.status),
                        currentMessage = dto.currentStageMessage,
                        completedPasses = dto.completedPasses,
                        totalPasses = dto.totalPasses,
                        stageLogs = dto.stages.map { it.message },
                    )
                },
            )

            res.fold(
                onSuccess = { tryOnResult ->
                    _activeResult.value = tryOnResult
                    _processingState.value = _processingState.value.copy(
                        isRunning = false,
                        status = TryOnJobStatus.COMPLETED,
                        completedResult = tryOnResult,
                    )
                },
                onFailure = { err ->
                    _processingState.value = _processingState.value.copy(
                        isRunning = false,
                        status = TryOnJobStatus.FAILED,
                        errorMessage = err.message ?: "Virtual try-on failed.",
                    )
                },
            )
        }
    }

    fun cancelActiveTryOn() {
        val jid = _processingState.value.jobId
        activeTryOnJob?.cancel()
        _processingState.value = _processingState.value.copy(
            isRunning = false,
            status = TryOnJobStatus.CANCELLED,
            currentMessage = "Cancelled by user.",
        )
        if (!jid.isNullOrBlank()) {
            viewModelScope.launch { repository.cancelBackendJob(jid) }
        }
    }

    fun openResult(result: TryOnResult) {
        _activeResult.value = result
    }

    fun toggleResultFavorite(result: TryOnResult) {
        viewModelScope.launch {
            val updated = !result.isFavorite
            repository.toggleResultFavorite(result.resultId, updated)
            if (_activeResult.value?.resultId == result.resultId) {
                _activeResult.value = result.copy(isFavorite = updated)
            }
        }
    }

    fun deleteResult(result: TryOnResult) {
        viewModelScope.launch {
            repository.deleteTryOnResult(result)
            if (_activeResult.value?.resultId == result.resultId) {
                _activeResult.value = null
            }
        }
    }

    fun deleteCapture(capture: CapturedPerson) {
        viewModelScope.launch {
            repository.deleteCapturedPerson(capture)
            if (_activeCapture.value?.captureId == capture.captureId) {
                _activeCapture.value = null
            }
        }
    }

    fun refreshBackendHealth() {
        viewModelScope.launch {
            _backendHealth.value = repository.checkBackendHealth()
        }
    }

    fun saveBackendSettings(url: String, apiKey: String, provider: String) {
        viewModelScope.launch {
            repository.settingsRepository.updateBackendConfig(url, apiKey, provider)
            refreshBackendHealth()
        }
    }

    fun setAutoDeleteCaptures(enabled: Boolean) {
        viewModelScope.launch {
            repository.settingsRepository.setAutoDeleteCaptures(enabled)
        }
    }

    fun setDarkModeOverride(mode: String) {
        viewModelScope.launch {
            repository.settingsRepository.setDarkModeOverride(mode)
        }
    }

    fun updateProfile(name: String, email: String) {
        viewModelScope.launch {
            repository.updateUserProfile(name, email)
        }
    }

    fun deleteAllPersonalData() {
        viewModelScope.launch {
            repository.deleteAllPersonalData()
            _activeCapture.value = null
            _selectedOutfitItems.value = emptyList()
            _activeResult.value = null
        }
    }
}
