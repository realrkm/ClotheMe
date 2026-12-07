package com.clotheme.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.ColorSwatchDots
import com.clotheme.core.designsystem.EditorialPill
import com.clotheme.core.designsystem.EditorialPrimaryButton
import com.clotheme.core.ml.ColorHarmonyEngine
import com.clotheme.core.model.CapturedPerson
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.VtonSlot
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OutfitSelectionScreen(
    activeCapture: CapturedPerson?,
    wardrobe: List<ClothingItem>,
    selectedItems: List<ClothingItem>,
    onBack: () -> Unit,
    onChangePhoto: () -> Unit,
    onAddClothing: () -> Unit,
    onToggleGarment: (ClothingItem) -> Unit,
    onTryOn: () -> Unit,
) {
    var activeSlot by remember { mutableStateOf<VtonSlot?>(null) }

    val displayedItems = remember(wardrobe, activeSlot) {
        if (activeSlot == null) wardrobe else wardrobe.filter { it.category.slot == activeSlot }
    }

    val harmonyHint = remember(selectedItems) {
        if (selectedItems.size >= 2) {
            val c1 = selectedItems[0].dominantColors.firstOrNull()
            val c2 = selectedItems[1].dominantColors.firstOrNull()
            if (c1 != null && c2 != null) ColorHarmonyEngine.scoreColorPair(c1, c2) else null
        } else null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Select Outfit", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = onAddClothing) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Import")
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selectedItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Layers: " + selectedItems.joinToString(" → ") { it.category.slot.displayName },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            harmonyHint?.let { (score, _) ->
                                EditorialPill(
                                    text = "${(score * 100).roundToInt()}% Colour Match",
                                    contentColor = ChampagneGold,
                                )
                            }
                        }
                    }
                    EditorialPrimaryButton(
                        text = if (selectedItems.isEmpty()) "Select Clothes to Try On" else "Try On (${selectedItems.size} item${if (selectedItems.size > 1) "s" else ""})",
                        enabled = activeCapture != null && selectedItems.isNotEmpty(),
                        onClick = onTryOn,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            // Captured Person Header Card
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (activeCapture != null) {
                        AsyncImage(
                            model = File(activeCapture.originalImagePath),
                            contentDescription = "Captured person",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(12.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeCapture.label.ifBlank { "Your Photograph" },
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${activeCapture.captureMode.displayName} · Identity preserved",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("No Person Photo Selected", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Capture a photo or choose a virtual model first.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    TextButton(onClick = onChangePhoto) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (activeCapture == null) "Capture" else "Change")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Slot Filter Tabs (Top, Bottom, Outerwear, Dress/Suit, Shoes, Accessories)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = activeSlot == null,
                        onClick = { activeSlot = null },
                        label = { Text("All (${wardrobe.size})") },
                    )
                }
                items(VtonSlot.entries) { slot ->
                    val hasSelected = selectedItems.any { it.category.slot == slot }
                    FilterChip(
                        selected = activeSlot == slot,
                        onClick = { activeSlot = if (activeSlot == slot) null else slot },
                        label = { Text(if (hasSelected) "${slot.displayName} ✓" else slot.displayName) },
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            if (displayedItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No garments in this slot yet. Tap Import to add clothes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(displayedItems, key = { it.clothingId }) { item ->
                        val isSelected = selectedItems.any { it.clothingId == item.clothingId }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 0.5.dp,
                                color = if (isSelected) ChampagneGold else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.clickable { onToggleGarment(item) },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AsyncImage(
                                        model = File(item.imagePath),
                                        contentDescription = item.itemName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(132.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = ChampagneGold,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = item.itemName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.category.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(4.dp))
                                ColorSwatchDots(hexColors = item.dominantColors)
                            }
                        }
                    }
                }
            }
        }
    }
}
