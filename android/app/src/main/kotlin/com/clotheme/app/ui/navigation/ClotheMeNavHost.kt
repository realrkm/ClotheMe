package com.clotheme.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.clotheme.app.ui.ClotheMeViewModel
import com.clotheme.app.ui.screens.AddClothingScreen
import com.clotheme.app.ui.screens.HomeDashboardScreen
import com.clotheme.app.ui.screens.OnboardingScreen
import com.clotheme.app.ui.screens.OutfitSelectionScreen
import com.clotheme.app.ui.screens.PersonCaptureScreen
import com.clotheme.app.ui.screens.ProcessingScreen
import com.clotheme.app.ui.screens.ProfileSettingsScreen
import com.clotheme.app.ui.screens.SplashScreen
import com.clotheme.app.ui.screens.TryOnResultScreen
import com.clotheme.app.ui.screens.WardrobeScreen
import com.clotheme.core.model.CaptureMode
import com.clotheme.core.model.ClothingCategory
import com.clotheme.feature.livetryon.LiveTryOnScreen

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val WARDROBE = "wardrobe"
    const val ADD_CLOTHING = "add_clothing"
    const val PERSON_CAPTURE = "person_capture"
    const val OUTFIT_SELECTION = "outfit_selection"
    const val PROCESSING = "processing"
    const val RESULT = "result"
    const val LIVE_TRYON = "live_tryon"
    const val PROFILE = "profile"
}

private data class BottomTab(val route: String, val label: String, val icon: ImageVector)

@Composable
fun ClotheMeNavHost(viewModel: ClotheMeViewModel) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val wardrobe by viewModel.wardrobe.collectAsStateWithLifecycle()
    val captures by viewModel.captures.collectAsStateWithLifecycle()
    val results by viewModel.tryOnResults.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val activeCapture by viewModel.activeCapture.collectAsStateWithLifecycle()
    val selectedOutfitItems by viewModel.selectedOutfitItems.collectAsStateWithLifecycle()
    val extractionState by viewModel.extractionState.collectAsStateWithLifecycle()
    val processingState by viewModel.processingState.collectAsStateWithLifecycle()
    val activeResult by viewModel.activeResult.collectAsStateWithLifecycle()
    val backendHealth by viewModel.backendHealth.collectAsStateWithLifecycle()
    val sharedImageUri by viewModel.pendingSharedImageUri.collectAsStateWithLifecycle()

    var initialWardrobeCategory by remember { mutableStateOf<ClothingCategory?>(null) }

    // Shopping Integration: auto-navigate to AddClothing when a garment image is shared from another app
    LaunchedEffect(sharedImageUri) {
        if (sharedImageUri != null) {
            navController.navigate(Routes.ADD_CLOTHING)
        }
    }

    val bottomTabs = remember {
        listOf(
            BottomTab(Routes.HOME, "Studio", Icons.Default.Home),
            BottomTab(Routes.WARDROBE, "Wardrobe", Icons.Default.Checkroom),
            BottomTab(Routes.OUTFIT_SELECTION, "Try-On", Icons.Default.AutoAwesome),
            BottomTab(Routes.PROFILE, "Profile", Icons.Default.Person),
        )
    }
    val showBottomBar = currentRoute in bottomTabs.map { it.route }

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomTabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = {
                                if (currentRoute != tab.route) {
                                    navController.navigate(tab.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.SPLASH) {
                SplashScreen(
                    onboardingCompleted = preferences.onboardingCompleted,
                    onNavigateToOnboarding = {
                        navController.navigate(Routes.ONBOARDING) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    },
                    onNavigateToHome = {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    },
                )
            }

            composable(Routes.ONBOARDING) {
                OnboardingScreen(
                    onFinished = {
                        viewModel.completeOnboarding()
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.ONBOARDING) { inclusive = true }
                        }
                    },
                )
            }

            composable(Routes.HOME) {
                HomeDashboardScreen(
                    userProfile = userProfile,
                    wardrobe = wardrobe,
                    recentResults = results,
                    recommendations = recommendations,
                    onStartTryOn = { navController.navigate(Routes.PERSON_CAPTURE) },
                    onOpenLivePreview = { navController.navigate(Routes.LIVE_TRYON) },
                    onOpenWardrobe = {
                        initialWardrobeCategory = null
                        navController.navigate(Routes.WARDROBE)
                    },
                    onAddClothing = { navController.navigate(Routes.ADD_CLOTHING) },
                    onOpenResult = { res ->
                        viewModel.openResult(res)
                        navController.navigate(Routes.RESULT)
                    },
                    onTryRecommendation = { rec ->
                        viewModel.setSelectedOutfitItems(rec.items)
                        if (activeCapture != null) {
                            navController.navigate(Routes.OUTFIT_SELECTION)
                        } else {
                            navController.navigate(Routes.PERSON_CAPTURE)
                        }
                    },
                    onSelectCategory = { cat ->
                        initialWardrobeCategory = cat
                        navController.navigate(Routes.WARDROBE)
                    },
                )
            }

            composable(Routes.WARDROBE) {
                WardrobeScreen(
                    wardrobe = wardrobe,
                    initialCategoryFilter = initialWardrobeCategory,
                    onAddClothing = { navController.navigate(Routes.ADD_CLOTHING) },
                    onToggleFavorite = viewModel::toggleClothingFavorite,
                    onUpdateItem = viewModel::updateClothingItem,
                    onDeleteItem = viewModel::deleteClothingItem,
                    onTryOnSelectedItems = { chosen ->
                        viewModel.setSelectedOutfitItems(chosen)
                        if (activeCapture != null) {
                            navController.navigate(Routes.OUTFIT_SELECTION)
                        } else {
                            navController.navigate(Routes.PERSON_CAPTURE)
                        }
                    },
                )
            }

            composable(Routes.ADD_CLOTHING) {
                val pendingUri = remember(sharedImageUri) { viewModel.consumeSharedImageUri() }
                AddClothingScreen(
                    extractionState = extractionState,
                    initialSharedUri = pendingUri,
                    onBack = {
                        viewModel.clearExtraction()
                        navController.popBackStack()
                    },
                    onExtractUri = viewModel::extractFromUri,
                    onUpdateCandidate = viewModel::updateCandidate,
                    onRemoveCandidate = viewModel::removeCandidate,
                    onSaveAll = { col, brand ->
                        viewModel.saveExtractedCandidates(col, brand) {
                            navController.popBackStack()
                        }
                    },
                )
            }

            composable(Routes.PERSON_CAPTURE) {
                PersonCaptureScreen(
                    existingCaptures = captures,
                    onBack = { navController.popBackStack() },
                    onCapturedFileConfirmed = { file, mode ->
                        viewModel.registerCaptureAndSelect(file, mode) {
                            navController.navigate(Routes.OUTFIT_SELECTION) {
                                popUpTo(Routes.PERSON_CAPTURE) { inclusive = true }
                            }
                        }
                    },
                    onImportedUriConfirmed = { uri, mode, isVirtualModel ->
                        viewModel.importPersonUri(uri, mode, isVirtualModel) {
                            navController.navigate(Routes.OUTFIT_SELECTION) {
                                popUpTo(Routes.PERSON_CAPTURE) { inclusive = true }
                            }
                        }
                    },
                    onSelectExistingCapture = { cap ->
                        viewModel.selectExistingCapture(cap)
                        navController.navigate(Routes.OUTFIT_SELECTION) {
                            popUpTo(Routes.PERSON_CAPTURE) { inclusive = true }
                        }
                    },
                )
            }

            composable(Routes.OUTFIT_SELECTION) {
                OutfitSelectionScreen(
                    activeCapture = activeCapture,
                    wardrobe = wardrobe,
                    selectedItems = selectedOutfitItems,
                    onBack = { navController.popBackStack() },
                    onChangePhoto = { navController.navigate(Routes.PERSON_CAPTURE) },
                    onAddClothing = { navController.navigate(Routes.ADD_CLOTHING) },
                    onToggleGarment = viewModel::toggleOutfitGarment,
                    onTryOn = {
                        viewModel.startTryOn {
                            navController.navigate(Routes.PROCESSING)
                        }
                    },
                )
            }

            composable(Routes.PROCESSING) {
                ProcessingScreen(
                    state = processingState,
                    onCompleted = {
                        navController.navigate(Routes.RESULT) {
                            popUpTo(Routes.PROCESSING) { inclusive = true }
                        }
                    },
                    onCancel = {
                        viewModel.cancelActiveTryOn()
                        navController.popBackStack()
                    },
                    onRetry = {
                        viewModel.startTryOn {}
                    },
                    onOpenSettings = {
                        navController.navigate(Routes.PROFILE)
                    },
                )
            }

            composable(Routes.RESULT) {
                TryOnResultScreen(
                    result = activeResult,
                    allResults = results,
                    imageStorage = viewModel.repository.imageStorage,
                    onBackToOutfitSelection = {
                        navController.navigate(Routes.OUTFIT_SELECTION) {
                            popUpTo(Routes.RESULT) { inclusive = true }
                        }
                    },
                    onRegenerate = {
                        viewModel.startTryOn {
                            navController.navigate(Routes.PROCESSING) {
                                popUpTo(Routes.RESULT) { inclusive = true }
                            }
                        }
                    },
                    onToggleFavorite = viewModel::toggleResultFavorite,
                )
            }

            composable(Routes.LIVE_TRYON) {
                LiveTryOnScreen(
                    wardrobeItems = wardrobe,
                    initialSelectedItem = selectedOutfitItems.firstOrNull(),
                    onBack = { navController.popBackStack() },
                    onCaptureForPhotoTryOn = { file, garment ->
                        viewModel.registerCaptureAndSelect(
                            file = file,
                            mode = CaptureMode.FULL_BODY,
                            preselectedGarment = garment,
                        ) {
                            navController.navigate(Routes.OUTFIT_SELECTION) {
                                popUpTo(Routes.LIVE_TRYON) { inclusive = true }
                            }
                        }
                    },
                )
            }

            composable(Routes.PROFILE) {
                ProfileSettingsScreen(
                    profile = userProfile,
                    preferences = preferences,
                    captures = captures,
                    results = results,
                    backendHealth = backendHealth,
                    onSaveProfile = viewModel::updateProfile,
                    onSaveBackendConfig = viewModel::saveBackendSettings,
                    onCheckHealth = viewModel::refreshBackendHealth,
                    onToggleAutoDelete = viewModel::setAutoDeleteCaptures,
                    onSelectDarkMode = viewModel::setDarkModeOverride,
                    onOpenResult = { res ->
                        viewModel.openResult(res)
                        navController.navigate(Routes.RESULT)
                    },
                    onDeleteResult = viewModel::deleteResult,
                    onDeleteCapture = viewModel::deleteCapture,
                    onDeleteAllData = viewModel::deleteAllPersonalData,
                )
            }
        }
    }
}
