package com.clotheme.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.clotheme.app.data.ImageStorageManager
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.EditorialPill
import com.clotheme.core.designsystem.EditorialPrimaryButton
import com.clotheme.core.model.TryOnResult
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TryOnResultScreen(
    result: TryOnResult?,
    allResults: List<TryOnResult>,
    imageStorage: ImageStorageManager,
    onBackToOutfitSelection: () -> Unit,
    onRegenerate: () -> Unit,
    onToggleFavorite: (TryOnResult) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sliderPosition by remember { mutableFloatStateOf(0.55f) }
    var showFullScreen by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(false) }
    var saveFeedback by remember { mutableStateOf<String?>(null) }

    if (result == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No try-on result selected", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                EditorialPrimaryButton(text = "Select Outfit", onClick = onBackToOutfitSelection)
            }
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Virtual Try-On Result", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBackToOutfitSelection) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to outfit selection")
                    }
                },
                actions = {
                    if (allResults.size >= 2) {
                        IconButton(onClick = { compareMode = !compareMode }) {
                            Icon(
                                Icons.Default.Compare,
                                contentDescription = "Compare outfits",
                                tint = if (compareMode) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    IconButton(onClick = { onToggleFavorite(result) }) {
                        Icon(
                            if (result.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (result.isFavorite) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (compareMode && allResults.size >= 2) {
                // Section 11: Multiple Outfit Side-by-Side Comparison
                val second = allResults.firstOrNull { it.resultId != result.resultId } ?: result
                Text("Side-by-Side Outfit Comparison", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).aspectRatio(0.72f),
                    ) {
                        AsyncImage(
                            model = File(result.generatedImagePath),
                            contentDescription = "Look A",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).aspectRatio(0.72f),
                    ) {
                        AsyncImage(
                            model = File(second.generatedImagePath),
                            contentDescription = "Look B",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            } else {
                // Interactive Before-and-After Comparison Slider
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.75f),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Generated image (Right / full base)
                        AsyncImage(
                            model = File(result.generatedImagePath),
                            contentDescription = "Generated virtual try-on",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Original image clipped to left of sliderPosition
                        AsyncImage(
                            model = File(result.originalPersonPath),
                            contentDescription = "Original photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .drawWithContent {
                                    clipRect(right = size.width * sliderPosition) {
                                        this@drawWithContent.drawContent()
                                    }
                                },
                        )

                        // Labels & Full-screen zoom trigger
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            EditorialPill(
                                text = "ORIGINAL",
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = Color.White,
                            )
                            EditorialPill(
                                text = "VIRTUAL TRY-ON",
                                containerColor = Color.Black.copy(alpha = 0.6f),
                                contentColor = ChampagneGold,
                            )
                        }

                        IconButton(
                            onClick = { showFullScreen = true },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.6f)),
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Full screen zoom", tint = Color.White)
                        }
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Slide to compare", style = MaterialTheme.typography.labelSmall)
                        Text("Provider: ${result.providerUsed}", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                    }
                    Slider(
                        value = sliderPosition,
                        onValueChange = { sliderPosition = it },
                        colors = SliderDefaults.colors(thumbColor = ChampagneGold, activeTrackColor = ChampagneGold),
                    )
                }
            }

            if (result.warnings.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        result.warnings.forEach { w ->
                            Text(w, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (saveFeedback != null) {
                Text(
                    text = saveFeedback!!,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ChampagneGold,
                )
            }

            // Primary Actions: Change Outfit (keep photo!) & Regenerate
            EditorialPrimaryButton(
                text = "Change Outfit / Swap Garment",
                onClick = onBackToOutfitSelection,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onRegenerate,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Regenerate")
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val ok = imageStorage.saveToDeviceGallery(
                                File(result.generatedImagePath),
                                "ClotheMe_${result.resultId}",
                            )
                            saveFeedback = if (ok) "Saved to Pictures/ClotheMe" else "Unable to save to gallery."
                        }
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save")
                }
                OutlinedButton(
                    onClick = {
                        val intent = imageStorage.createShareIntent(File(result.generatedImagePath))
                        context.startActivity(intent)
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }
        }
    }

    // Pinch-to-Zoom Full Screen Dialog
    if (showFullScreen) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offsetX by remember { mutableFloatStateOf(0f) }
        var offsetY by remember { mutableFloatStateOf(0f) }

        Dialog(
            onDismissRequest = { showFullScreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                            if (scale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    },
            ) {
                AsyncImage(
                    model = File(result.generatedImagePath),
                    contentDescription = "Zoomable result",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offsetX,
                            translationY = offsetY,
                        ),
                )
                IconButton(
                    onClick = { showFullScreen = false },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(20.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.6f)),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }
}
