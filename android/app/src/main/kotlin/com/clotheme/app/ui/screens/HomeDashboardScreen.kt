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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.clotheme.core.designsystem.EditorialSectionHeader
import com.clotheme.core.model.ClothingCategory
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.OutfitRecommendation
import com.clotheme.core.model.TryOnResult
import com.clotheme.core.model.UserProfile
import java.io.File
import kotlin.math.roundToInt

@Composable
fun HomeDashboardScreen(
    userProfile: UserProfile,
    wardrobe: List<ClothingItem>,
    recentResults: List<TryOnResult>,
    recommendations: List<OutfitRecommendation>,
    onStartTryOn: () -> Unit,
    onOpenLivePreview: () -> Unit,
    onOpenWardrobe: () -> Unit,
    onAddClothing: () -> Unit,
    onOpenResult: (TryOnResult) -> Unit,
    onTryRecommendation: (OutfitRecommendation) -> Unit,
    onSelectCategory: (ClothingCategory) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Editorial greeting
        item {
            Column {
                Text(
                    text = "ATELIER STUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = ChampagneGold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Welcome back, ${userProfile.name}",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Primary Hero Card: Start Virtual Try-On
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    EditorialPill(
                        text = "IDENTITY-PRESERVING AI",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Your Personal Virtual Fitting Room",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Capture a full-body or upper-body photo and try on complete layered outfits from your digital wardrobe.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    EditorialPrimaryButton(
                        text = "Start Virtual Try-On",
                        onClick = onStartTryOn,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onAddClothing,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Clothes")
                        }
                        OutlinedButton(
                            onClick = onOpenLivePreview,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Live Preview")
                        }
                    }
                }
            }
        }

        // My Wardrobe quick strip
        item {
            EditorialSectionHeader(
                title = "My Wardrobe",
                subtitle = "${wardrobe.size} item(s) curated",
                action = {
                    TextButton(onClick = onOpenWardrobe) { Text("View all") }
                },
            )
            Spacer(Modifier.height(12.dp))
            if (wardrobe.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onAddClothing),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(Icons.Default.Checkroom, contentDescription = null, tint = ChampagneGold)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Start your digital wardrobe", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Import a photo with one or multiple garments for AI cutout extraction.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(wardrobe.take(10), key = { it.clothingId }) { item ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .width(132.dp)
                                .clickable(onClick = onOpenWardrobe),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                AsyncImage(
                                    model = File(item.imagePath),
                                    contentDescription = item.itemName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = item.itemName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                ColorSwatchDots(hexColors = item.dominantColors)
                            }
                        }
                    }
                }
            }
        }

        // Featured Colour-Matched Outfit Suggestions (Section 11)
        if (recommendations.isNotEmpty()) {
            item {
                EditorialSectionHeader(
                    title = "Curated Outfit Suggestions",
                    subtitle = "Colour-matched from your wardrobe",
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recommendations) { rec ->
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .width(248.dp)
                                .clickable { onTryRecommendation(rec) },
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    EditorialPill(text = rec.collection.displayName)
                                    Text(
                                        text = "${(rec.harmonyScore * 100).roundToInt()}% match",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ChampagneGold,
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = rec.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = rec.rationale,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    rec.items.take(3).forEach { g ->
                                        AsyncImage(
                                            model = File(g.imagePath),
                                            contentDescription = g.itemName,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recent Try-Ons
        if (recentResults.isNotEmpty()) {
            item {
                EditorialSectionHeader(
                    title = "Recent Try-Ons",
                    subtitle = "${recentResults.size} generated look(s)",
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(recentResults.take(8), key = { it.resultId }) { res ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .width(148.dp)
                                .height(210.dp)
                                .clickable { onOpenResult(res) },
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = File(res.generatedImagePath),
                                    contentDescription = "Try-on result",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(8.dp),
                                ) {
                                    Text(
                                        text = res.providerUsed.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Clothing Categories quick filter strip
        item {
            EditorialSectionHeader(title = "Categories")
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ClothingCategory.entries) { cat ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onSelectCategory(cat) },
                    ) {
                        Text(
                            text = cat.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}
