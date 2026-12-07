package com.clotheme.app.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.EditorialPrimaryButton
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val stepLabel: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val privacyNote: String,
)

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
) {
    val pages = remember {
        listOf(
            OnboardingPage(
                stepLabel = "01 / CURATE",
                title = "Import Your Favourite Clothes",
                description = "Upload a flat-lay, mannequin, or outfit photo. ClotheMe automatically separates each garment with a clean transparent background.",
                icon = Icons.Default.PhotoLibrary,
                privacyNote = "Photo access is only used to import clothing images you explicitly select.",
            ),
            OnboardingPage(
                stepLabel = "02 / CAPTURE",
                title = "Capture Your Photograph",
                description = "Use intelligent Full-Body or Upper-Body camera guidance with real-time framing and lighting feedback.",
                icon = Icons.Default.CameraAlt,
                privacyNote = "Camera access is required only during live capture. Your photos stay private on your device.",
            ),
            OnboardingPage(
                stepLabel = "03 / STYLE",
                title = "Assemble Complete Outfits",
                description = "Pair tops, trousers, outerwear, dresses, and shoes with colour-harmony suggestions from your digital wardrobe.",
                icon = Icons.Default.Checkroom,
                privacyNote = "Your wardrobe works 100% offline in your private local database.",
            ),
            OnboardingPage(
                stepLabel = "04 / TRY ON",
                title = "See Yourself Wearing It",
                description = "Our layered AI Virtual Try-On engine transfers fabric texture, patterns, and natural folds while preserving your real face and identity.",
                icon = Icons.Default.AutoAwesome,
                privacyNote = "Backend try-on jobs auto-purge images after completion and never train on your photos.",
            ),
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    var permissionsStatus by remember { mutableStateOf<String?>(null) }

    val permissionsToRequest = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.READ_MEDIA_IMAGES)
            } else {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val cam = grants[Manifest.permission.CAMERA] == true
        permissionsStatus = if (cam) {
            "Permissions granted. You're ready for your virtual fitting room."
        } else {
            "You can grant camera & photo permissions later in Settings."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 24.dp, vertical = 32.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ClotheMe",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            TextButton(onClick = onFinished) {
                Text("Skip", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { index ->
            val page = pages[index]
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(112.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(48.dp),
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
                Text(
                    text = page.stepLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = page.description,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(24.dp))
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = ChampagneGold,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = page.privacyNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Page indicators
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(pages.size) { i ->
                val active = pagerState.currentPage == i
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .height(6.dp)
                        .size(width = if (active) 24.dp else 6.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(if (active) ChampagneGold else MaterialTheme.colorScheme.outline),
                )
            }
        }

        if (permissionsStatus != null) {
            Text(
                text = permissionsStatus!!,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            )
        }

        if (pagerState.currentPage == pages.lastIndex) {
            OutlinedButton(
                onClick = { permissionLauncher.launch(permissionsToRequest) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("Grant Camera & Photo Permissions")
            }
            Spacer(Modifier.height(10.dp))
            EditorialPrimaryButton(
                text = "Enter Fitting Room",
                onClick = onFinished,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            EditorialPrimaryButton(
                text = "Continue",
                onClick = {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
